package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.PhysicalSaleNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.MerchantLoyaltyRate;
import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPhysicalSaleUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyRatePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.PhysicalPaymentMessage;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.TransactionApprovedMessage;
import fr.miage.collectivit.salesservice.domain.port.out.PhysicalSaleTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class PhysicalSaleService implements ProcessPhysicalSaleUseCase {

  private static final DateTimeFormatter DATE_FORMATTER =
      DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

  private final PhysicalSaleTransactionPersistencePort physicalSalePort;
  private final LoyaltyRatePort loyaltyRatePort;
  private final OrderEventPublisherPort eventPublisherPort;
  private final TransactionPort transactionPort;
  private final StoreGatewayPort storeGatewayPort;

  public PhysicalSaleService(
      PhysicalSaleTransactionPersistencePort physicalSalePort, LoyaltyRatePort loyaltyRatePort) {
    this(physicalSalePort, loyaltyRatePort, null, null, null);
  }

  public PhysicalSaleService(
      PhysicalSaleTransactionPersistencePort physicalSalePort,
      LoyaltyRatePort loyaltyRatePort,
      OrderEventPublisherPort eventPublisherPort) {
    this(physicalSalePort, loyaltyRatePort, eventPublisherPort, null, null);
  }

  public PhysicalSaleService(
      PhysicalSaleTransactionPersistencePort physicalSalePort,
      LoyaltyRatePort loyaltyRatePort,
      OrderEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort) {
    this(physicalSalePort, loyaltyRatePort, eventPublisherPort, transactionPort, null);
  }

  public PhysicalSaleService(
      PhysicalSaleTransactionPersistencePort physicalSalePort,
      LoyaltyRatePort loyaltyRatePort,
      OrderEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort,
      StoreGatewayPort storeGatewayPort) {
    this.physicalSalePort = physicalSalePort;
    this.loyaltyRatePort = loyaltyRatePort;
    this.eventPublisherPort = eventPublisherPort;
    this.transactionPort = transactionPort;
    this.storeGatewayPort = storeGatewayPort;
  }

  @Override
  public void verifyMerchantOwnsStore(UUID storeUid, String callerRole, String rawBearerToken) {
    if (!"MERCHANT".equalsIgnoreCase(callerRole)) {
      return;
    }
    if (storeGatewayPort == null) {
      throw new ForbiddenException("Access denied: unable to verify merchant store ownership");
    }
    Set<UUID> merchantStoreUids = storeGatewayPort.getMerchantStoreUids(rawBearerToken);
    if (storeUid == null || !merchantStoreUids.contains(storeUid)) {
      throw new ForbiddenException(
          "Access denied: merchants can only record sales for their own stores");
    }
  }

  @Override
  @SuppressWarnings("PMD.LawOfDemeter")
  public PhysicalSaleTransaction recordPhysicalSale(
      RecordPhysicalSaleCommand command, String callerUserId) {
    MerchantLoyaltyRate loyaltyRate = loyaltyRatePort.getStoreLoyaltyRate(command.storeUid());

    BigDecimal normalizedAmount = command.amount().setScale(2, RoundingMode.HALF_UP);
    BigDecimal pointsEarned = calculatePoints(normalizedAmount, loyaltyRate);
    String rateApplied =
        String.format(
            Locale.ROOT,
            "%.2f EUR = %.1f PTS",
            loyaltyRate.euroAmount(),
            loyaltyRate.pointsReward());

    String transactionReference = generateTransactionReference();
    String effectiveMerchantId = hasText(callerUserId) ? callerUserId.trim() : "ANONYMOUS_MERCHANT";
    String currency =
        hasText(command.currency()) ? command.currency().trim().toUpperCase(Locale.ROOT) : "EUR";
    String paymentMethod =
        hasText(command.paymentMethod())
            ? command.paymentMethod().trim().toUpperCase(Locale.ROOT)
            : "PHYSICAL";

    PhysicalSaleTransaction transaction =
        PhysicalSaleTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference(transactionReference)
            .storeUid(command.storeUid())
            .merchantId(effectiveMerchantId)
            .clientCode(command.clientCode().trim().toUpperCase(Locale.ROOT))
            .customerId(hasText(command.customerId()) ? command.customerId().trim() : null)
            .amount(normalizedAmount)
            .currency(currency)
            .pointsEarned(pointsEarned)
            .pointsRateApplied(rateApplied)
            .paymentMethod(paymentMethod)
            .status(PhysicalSaleTransaction.DEFAULT_STATUS)
            .createdAt(Instant.now())
            .build();

    PhysicalSaleTransaction saved =
        transactionPort != null
            ? transactionPort.executeInTransaction(() -> physicalSalePort.save(transaction))
            : physicalSalePort.save(transaction);
    if (saved != null) {
      publishKafkaEvents(saved);
    }

    if (log.isInfoEnabled()) {
      log.info(
          "Physical in-store sale recorded: reference={}, storeUid={}, clientCode={}, amount={} {}, pointsEarned={} ({})",
          saved.getTransactionReference(),
          saved.getStoreUid(),
          saved.getClientCode(),
          saved.getAmount(),
          saved.getCurrency(),
          saved.getPointsEarned(),
          saved.getPointsRateApplied());
    }

    return saved;
  }

  @SuppressWarnings("PMD.LawOfDemeter")
  private void publishKafkaEvents(PhysicalSaleTransaction saved) {
    if (eventPublisherPort == null) {
      return;
    }
    eventPublisherPort.publishPhysicalPaymentCompleted(
        new PhysicalPaymentMessage(
            saved.getTransactionReference(),
            saved.getStoreUid(),
            saved.getClientCode(),
            saved.getCustomerId(),
            saved.getAmount(),
            saved.getCurrency(),
            saved.getCreatedAt()));

    if (hasText(saved.getCustomerId())) {
      Double amountValue = saved.getAmount() != null ? saved.getAmount().doubleValue() : null;
      eventPublisherPort.publishTransactionApproved(
          new TransactionApprovedMessage(
              saved.getCustomerId().trim(),
              saved.getUid().toString(),
              saved.getTransactionReference(),
              amountValue,
              saved.getCurrency(),
              saved.getCreatedAt()));
    }
  }

  @Override
  public Optional<PhysicalSaleTransaction> findPhysicalSaleByReference(String reference) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> physicalSalePort.findByTransactionReference(reference))
        : physicalSalePort.findByTransactionReference(reference);
  }

  @Override
  public PhysicalSaleTransaction getPhysicalSaleByReference(String reference) {
    return findPhysicalSaleByReference(reference)
        .orElseThrow(() -> new PhysicalSaleNotFoundException(reference));
  }

  public BigDecimal calculatePoints(BigDecimal amount, MerchantLoyaltyRate rate) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || rate == null) {
      return BigDecimal.ZERO.setScale(1, RoundingMode.UNNECESSARY);
    }
    BigDecimal euroAmount = rate.euroAmount();
    BigDecimal pointsReward = rate.pointsReward();
    if (euroAmount == null
        || euroAmount.compareTo(BigDecimal.ZERO) <= 0
        || pointsReward == null
        || pointsReward.compareTo(BigDecimal.ZERO) <= 0) {
      return BigDecimal.ZERO.setScale(1, RoundingMode.UNNECESSARY);
    }

    BigDecimal rawPoints =
        amount.multiply(pointsReward).divide(euroAmount, 4, RoundingMode.HALF_UP);
    BigDecimal two = BigDecimal.valueOf(2);
    BigDecimal halfSteps = rawPoints.multiply(two).setScale(0, RoundingMode.FLOOR);
    return halfSteps.divide(two, 1, RoundingMode.UNNECESSARY);
  }

  private String generateTransactionReference() {
    String datePart = DATE_FORMATTER.format(Instant.now());
    String randomPart =
        UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    return "PHYS-" + datePart + "-" + randomPart;
  }

  private boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
