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
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@SuppressWarnings("PMD.TooManyMethods")
public class PaymentService implements ProcessPaymentUseCase {

  private final BankGatewayPort bankGatewayPort;
  private final PaymentTransactionPersistencePort paymentTransactionPort;
  private final OrderEventPublisherPort eventPublisherPort;
  private final TransactionPort transactionPort;

  public PaymentService(
      BankGatewayPort bankGatewayPort, PaymentTransactionPersistencePort paymentTransactionPort) {
    this(bankGatewayPort, paymentTransactionPort, null, null);
  }

  public PaymentService(
      BankGatewayPort bankGatewayPort,
      PaymentTransactionPersistencePort paymentTransactionPort,
      OrderEventPublisherPort eventPublisherPort) {
    this(bankGatewayPort, paymentTransactionPort, eventPublisherPort, null);
  }

  public PaymentService(
      BankGatewayPort bankGatewayPort,
      PaymentTransactionPersistencePort paymentTransactionPort,
      OrderEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort) {
    this.bankGatewayPort = bankGatewayPort;
    this.paymentTransactionPort = paymentTransactionPort;
    this.eventPublisherPort = eventPublisherPort;
    this.transactionPort = transactionPort;
  }

  @Override
  @SuppressWarnings("PMD.LawOfDemeter")
  public PaymentTransaction authorizePayment(AuthorizePaymentCommand command, String userId) {
    BankAuthResult gatewayResponse =
        bankGatewayPort.authorize(
            new BankAuthCommand(
                command.amount(), command.currency(), command.reference(), command.paymentToken()));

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
            .reference(command.reference().trim())
            .amount(command.amount())
            .currency(command.currency().trim().toUpperCase(Locale.ROOT))
            .status(PaymentTransaction.RG001_APPROVED_STATUS)
            .authorizationCode(authorizationCode)
            .paymentMethodToken(command.paymentToken().trim())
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

    return saved;
  }

  private PaymentTransaction saveTransaction(PaymentTransaction transaction) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(() -> paymentTransactionPort.save(transaction))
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

  @Override
  public PaymentTransaction findPaymentByReference(String reference) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () ->
                paymentTransactionPort
                    .findFirstByReferenceOrderByCreatedAtDesc(reference)
                    .orElseThrow(() -> new PaymentNotFoundException(reference)))
        : paymentTransactionPort
            .findFirstByReferenceOrderByCreatedAtDesc(reference)
            .orElseThrow(() -> new PaymentNotFoundException(reference));
  }

  @Override
  public List<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to) {
    validateUserTransactionsQuery(userId, from, to);
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () ->
                paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
                    trimmed, PaymentTransaction.RG001_APPROVED_STATUS, from, to))
        : paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            trimmed, PaymentTransaction.RG001_APPROVED_STATUS, from, to);
  }

  @Override
  public DomainPage<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to, DomainPageRequest pageRequest) {
    validateUserTransactionsQuery(userId, from, to);
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () ->
                paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
                    trimmed, PaymentTransaction.RG001_APPROVED_STATUS, from, to, pageRequest))
        : paymentTransactionPort.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            trimmed, PaymentTransaction.RG001_APPROVED_STATUS, from, to, pageRequest);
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
  public String getUserIdByReference(String reference) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () ->
                paymentTransactionPort
                    .findFirstByReferenceOrderByCreatedAtDesc(reference)
                    .map(PaymentTransaction::getUserId)
                    .orElse(null))
        : paymentTransactionPort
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
