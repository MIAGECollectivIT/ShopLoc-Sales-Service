package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.PaymentGatewayException;
import fr.miage.collectivit.salesservice.domain.exception.PaymentNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort.BankAuthCommand;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort.BankAuthResult;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.TransactionApprovedMessage;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.dto.PageResponse;
import fr.miage.collectivit.salesservice.dto.PaymentAuthorizationRequest;
import fr.miage.collectivit.salesservice.dto.PaymentAuthorizationResponse;
import fr.miage.collectivit.salesservice.dto.UserPaymentTransactionResponse;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@SuppressWarnings("PMD.TooManyMethods")
public class PaymentService implements ProcessPaymentUseCase {

  private final BankGatewayPort bankGatewayPort;
  private final PaymentTransactionPersistencePort paymentTransactionPort;
  private final OrderEventPublisherPort eventPublisherPort;

  @Autowired(required = false)
  private TransactionTemplate transactionTemplate;

  public PaymentService(
      BankGatewayPort bankGatewayPort, PaymentTransactionPersistencePort paymentTransactionPort) {
    this(bankGatewayPort, paymentTransactionPort, null);
  }

  @Autowired
  public PaymentService(
      BankGatewayPort bankGatewayPort,
      PaymentTransactionPersistencePort paymentTransactionPort,
      @Autowired(required = false) OrderEventPublisherPort eventPublisherPort) {
    this.bankGatewayPort = bankGatewayPort;
    this.paymentTransactionPort = paymentTransactionPort;
    this.eventPublisherPort = eventPublisherPort;
  }

  @SuppressWarnings("PMD.LawOfDemeter")
  public PaymentAuthorizationResponse authorizePayment(
      PaymentAuthorizationRequest request, String userId) {
    BankAuthResult gatewayResponse =
        bankGatewayPort.authorize(
            new BankAuthCommand(
                request.amount(), request.currency(), request.reference(), request.paymentToken()));

    if (!PaymentTransaction.RG001_APPROVED_STATUS.equals(gatewayResponse.status())) {
      throw new PaymentGatewayException(
          "Bank authorization rejected under RG001 with status: " + gatewayResponse.status());
    }

    String authorizationCode =
        hasText(gatewayResponse.authorizationCode())
            ? gatewayResponse.authorizationCode()
            : "AUTH-" + UUID.randomUUID();
    String transactionId =
        hasText(gatewayResponse.transactionId())
            ? gatewayResponse.transactionId()
            : "TXN-" + UUID.randomUUID();

    PaymentTransaction transaction =
        PaymentTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionId(transactionId)
            .reference(request.reference().trim())
            .amount(request.amount())
            .currency(request.currency().trim().toUpperCase(Locale.ROOT))
            .status(PaymentTransaction.RG001_APPROVED_STATUS)
            .authorizationCode(authorizationCode)
            .paymentMethodToken(request.paymentToken().trim())
            .userId(userId)
            .createdAt(parseInstantOrDefault(gatewayResponse.timestamp()))
            .build();

    PaymentTransaction saved = saveTransaction(transaction);
    publishApprovedEvent(saved);

    if (log.isInfoEnabled()) {
      log.info(
          "Payment authorized under RG001: reference={}, transactionId={}, authorizationCode={}, amount={} {}",
          saved.getReference(),
          saved.getTransactionId(),
          saved.getAuthorizationCode(),
          saved.getAmount(),
          saved.getCurrency());
    }

    return PaymentAuthorizationResponse.fromDomain(saved);
  }

  private PaymentTransaction saveTransaction(PaymentTransaction transaction) {
    return transactionTemplate != null
        ? transactionTemplate.execute(status -> paymentTransactionPort.save(transaction))
        : paymentTransactionPort.save(transaction);
  }

  @SuppressWarnings("PMD.LawOfDemeter")
  private void publishApprovedEvent(PaymentTransaction saved) {
    if (eventPublisherPort == null || saved == null) {
      return;
    }
    Double amountValue = saved.getAmount() != null ? saved.getAmount().doubleValue() : null;
    eventPublisherPort.publishTransactionApproved(
        new TransactionApprovedMessage(
            saved.getUserId(),
            saved.getUid().toString(),
            saved.getReference(),
            amountValue,
            saved.getCurrency(),
            saved.getCreatedAt()));
  }

  @Transactional(readOnly = true)
  public PaymentAuthorizationResponse getByReference(String reference) {
    return PaymentAuthorizationResponse.fromDomain(findPaymentByReference(reference));
  }

  @Override
  @Transactional(readOnly = true)
  public PaymentTransaction findPaymentByReference(String reference) {
    return paymentTransactionPort
        .findFirstByReferenceOrderByCreatedAtDesc(reference)
        .orElseThrow(() -> new PaymentNotFoundException(reference));
  }

  @Transactional(readOnly = true)
  public List<UserPaymentTransactionResponse> getUserTransactions(
      String userId, Instant from, Instant to) {
    return findUserApprovedPayments(userId, from, to).stream()
        .map(UserPaymentTransactionResponse::fromDomain)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to) {
    validateUserTransactionsQuery(userId, from, to);
    return paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
        userId.trim(), PaymentTransaction.RG001_APPROVED_STATUS, from, to);
  }

  @Transactional(readOnly = true)
  public PageResponse<UserPaymentTransactionResponse> getUserTransactions(
      String userId, Instant from, Instant to, Pageable pageable) {
    DomainPage<PaymentTransaction> page =
        findUserApprovedPayments(
            userId,
            from,
            to,
            new DomainPageRequest(pageable.getPageNumber(), pageable.getPageSize()));
    List<UserPaymentTransactionResponse> content =
        page.content().stream().map(UserPaymentTransactionResponse::fromDomain).toList();
    return new PageResponse<>(
        content,
        page.pageNumber(),
        page.pageSize(),
        page.totalElements(),
        page.totalPages(),
        page.pageNumber() == 0,
        page.totalPages() == 0 || page.pageNumber() >= page.totalPages() - 1);
  }

  @Override
  @Transactional(readOnly = true)
  public DomainPage<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to, DomainPageRequest pageRequest) {
    validateUserTransactionsQuery(userId, from, to);
    return paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
        userId.trim(), PaymentTransaction.RG001_APPROVED_STATUS, from, to, pageRequest);
  }

  private void validateUserTransactionsQuery(String userId, Instant from, Instant to) {
    if (!hasText(userId)) {
      throw new IllegalArgumentException("User ID must not be blank");
    }
    if (from == null || to == null) {
      throw new IllegalArgumentException("Both 'from' and 'to' date parameters are required");
    }
    if (from.isAfter(to)) {
      throw new IllegalArgumentException(
          "The 'from' timestamp must be before or equal to 'to' timestamp");
    }
  }

  @Override
  @Transactional(readOnly = true)
  public String getUserIdByReference(String reference) {
    return paymentTransactionPort
        .findFirstByReferenceOrderByCreatedAtDesc(reference)
        .map(PaymentTransaction::getUserId)
        .orElse(null);
  }

  private boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  private Instant parseInstantOrDefault(String isoTimestamp) {
    if (!hasText(isoTimestamp)) {
      return Instant.now();
    }
    try {
      return Instant.parse(isoTimestamp);
    } catch (DateTimeParseException ex) {
      return Instant.now();
    }
  }
}
