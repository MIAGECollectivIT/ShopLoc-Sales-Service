package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase.AuthorizePaymentCommand;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

/**
 * Service managing citizen digital wallet balance, online bank reloads (SLE-15), real-time balance
 * queries (SLE-17), and transaction history auditing (SLE-18).
 */
@Slf4j
@SuppressWarnings({
  "PMD.LawOfDemeter",
  "PMD.AvoidDuplicateLiterals",
  "PMD.AvoidCatchingGenericException",
  "PMD.TooManyMethods",
  "PMD.CouplingBetweenObjects",
  "PMD.GodClass"
})
public class WalletService implements ManageWalletUseCase {

  public static final BigDecimal MIN_RELOAD_AMOUNT = new BigDecimal("5.00");
  public static final BigDecimal MAX_RELOAD_AMOUNT = new BigDecimal("100.00");
  public static final BigDecimal MAX_WEEKLY_RELOAD_AMOUNT = new BigDecimal("250.00");
  public static final int ROLLING_LIMIT_DAYS = 7;
  public static final int IDEMPOTENCY_TTL_HOURS = 24;
  private static final String DEFAULT_CURRENCY = "EUR";
  private static final String DEFAULT_PAYMENT_TOKEN = "tok_visa_4242";

  private final WalletPersistencePort walletPort;
  private final WalletTransactionPersistencePort walletTransactionPort;
  private final ProcessPaymentUseCase paymentUseCase;
  private final WalletAuditService walletAuditService;
  private final TransactionPort transactionPort;

  public WalletService(
      WalletPersistencePort walletPort,
      WalletTransactionPersistencePort walletTransactionPort,
      ProcessPaymentUseCase paymentUseCase,
      WalletAuditService walletAuditService) {
    this(walletPort, walletTransactionPort, paymentUseCase, walletAuditService, null);
  }

  public WalletService(
      WalletPersistencePort walletPort,
      WalletTransactionPersistencePort walletTransactionPort,
      ProcessPaymentUseCase paymentUseCase,
      WalletAuditService walletAuditService,
      TransactionPort transactionPort) {
    this.walletPort = walletPort;
    this.walletTransactionPort = walletTransactionPort;
    this.paymentUseCase = paymentUseCase;
    this.walletAuditService = walletAuditService;
    this.transactionPort = transactionPort;
  }

  @Override
  public Wallet findOrCreateWallet(String userId) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(() -> getOrCreateWalletEntity(userId))
        : getOrCreateWalletEntity(userId);
  }

  /** Retrieves or provisions the wallet for the given citizen user (SLE-17). */
  public Wallet getOrCreateWalletEntity(String userId) {
    String trimmedUserId = userId.trim();
    return walletPort
        .findByUserId(trimmedUserId)
        .orElseGet(
            () -> {
              try {
                return walletPort.save(
                    Wallet.builder()
                        .uid(UUID.randomUUID())
                        .userId(trimmedUserId)
                        .balance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .currency(DEFAULT_CURRENCY)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build());
              } catch (RuntimeException ex) {
                return walletPort.findByUserId(trimmedUserId).orElseThrow(() -> ex);
              }
            });
  }

  /**
   * Retrieves or provisions the wallet with a pessimistic write lock (SELECT FOR UPDATE) to
   * strictly serialize concurrent modifications and prevent double-spending race conditions.
   */
  public Wallet getOrCreateWalletEntityForUpdate(String userId) {
    String trimmedUserId = userId.trim();
    return walletPort
        .findByUserIdForUpdate(trimmedUserId)
        .orElseGet(() -> getOrCreateWalletEntity(trimmedUserId));
  }

  /**
   * Calculates the remaining available reload amount for the citizen over a rolling 7-day window.
   */
  @Override
  public BigDecimal getWeeklyReloadRemaining(String userId) {
    Instant sevenDaysAgo = Instant.now().minus(ROLLING_LIMIT_DAYS, ChronoUnit.DAYS);
    String trimmed = userId.trim();
    BigDecimal sumRecent =
        transactionPort != null
            ? transactionPort.executeReadOnly(
                () ->
                    walletTransactionPort.sumAmountByUserIdAndTypeAndCreatedAtAfter(
                        trimmed, WalletTransactionType.TOPUP, sevenDaysAgo))
            : walletTransactionPort.sumAmountByUserIdAndTypeAndCreatedAtAfter(
                trimmed, WalletTransactionType.TOPUP, sevenDaysAgo);
    if (sumRecent == null) {
      sumRecent = BigDecimal.ZERO;
    }
    BigDecimal remaining = MAX_WEEKLY_RELOAD_AMOUNT.subtract(sumRecent);
    return remaining.compareTo(BigDecimal.ZERO) < 0
        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        : remaining.setScale(2, RoundingMode.HALF_UP);
  }

  /** Retrieves the current real-time balance of the citizen's wallet (SLE-17). */
  @Override
  public WalletSnapshot getWallet(String userId) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> doGetWallet(userId))
        : doGetWallet(userId);
  }

  private WalletSnapshot doGetWallet(String userId) {
    String trimmedUserId = userId.trim();
    BigDecimal weeklyRemaining = getWeeklyReloadRemaining(trimmedUserId);
    Wallet resolved =
        walletPort
            .findByUserId(trimmedUserId)
            .orElseGet(
                () ->
                    Wallet.builder()
                        .userId(trimmedUserId)
                        .balance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .currency(DEFAULT_CURRENCY)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build());
    return new WalletSnapshot(resolved, weeklyRemaining);
  }

  /**
   * Reloads the citizen wallet with idempotency replay protection and 7-day rolling limit check.
   */
  @Override
  public WalletSnapshot reload(String userId, ReloadWalletCommand command) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(() -> doReload(userId, command))
        : doReload(userId, command);
  }

  private WalletSnapshot doReload(String userId, ReloadWalletCommand command) {
    String trimmedUserId = userId.trim();
    String effectiveKey =
        (command.idempotencyKey() != null && !command.idempotencyKey().isBlank())
            ? command.idempotencyKey().trim()
            : null;

    BigDecimal amount = command.amount().setScale(2, RoundingMode.HALF_UP);
    validateReloadAmount(amount);

    // Lock the citizen wallet first to serialize operations and guarantee accurate rolling limit
    // and idempotency checks
    Wallet wallet = getOrCreateWalletEntityForUpdate(trimmedUserId);

    Optional<WalletSnapshot> replayed = checkIdempotentReload(trimmedUserId, effectiveKey);
    if (replayed.isPresent()) {
      return replayed.get();
    }

    verifyWeeklyReloadLimit(trimmedUserId, amount);

    String paymentToken =
        (command.paymentToken() != null && !command.paymentToken().isBlank())
            ? command.paymentToken().trim()
            : DEFAULT_PAYMENT_TOKEN;

    String paymentReference = generateReference("WRL-");
    AuthorizePaymentCommand payRequest =
        new AuthorizePaymentCommand(amount, DEFAULT_CURRENCY, paymentReference, paymentToken);

    // Call external bank gateway through ProcessPaymentUseCase (RG001 verification)
    PaymentTransaction payResponse;
    try {
      payResponse = paymentUseCase.authorizePayment(payRequest, trimmedUserId);
    } catch (RuntimeException ex) {
      walletAuditService.recordFailedReload(trimmedUserId, amount, ex.getMessage());
      throw ex;
    }

    BigDecimal newBalance = wallet.credit(amount);
    Wallet savedWallet = walletPort.save(wallet);

    // Record the audit transaction (SLE-18)
    String txRef = generateReference("WTX-");
    WalletTransaction tx =
        WalletTransaction.builder()
            .uid(UUID.randomUUID())
            .wallet(savedWallet)
            .userId(trimmedUserId)
            .transactionReference(txRef)
            .amount(amount)
            .type(WalletTransactionType.TOPUP)
            .status("SUCCESS")
            .paymentReference(payResponse.getReference())
            .description("Rechargement porte-monnaie par carte bancaire")
            .balanceAfter(newBalance)
            .idempotencyKey(effectiveKey)
            .createdAt(Instant.now())
            .build();
    walletTransactionPort.save(tx);

    if (log.isInfoEnabled()) {
      log.info(
          "Wallet successfully reloaded: userId={}, amount={} EUR, newBalance={} EUR, txRef={}, idempotencyKey={}",
          trimmedUserId,
          amount,
          newBalance,
          txRef,
          effectiveKey);
    }

    return new WalletSnapshot(savedWallet, getWeeklyReloadRemaining(trimmedUserId));
  }

  private Optional<WalletSnapshot> checkIdempotentReload(String userId, String effectiveKey) {
    if (effectiveKey == null) {
      return Optional.empty();
    }
    Optional<WalletTransaction> existingTx =
        walletTransactionPort.findByUserIdAndIdempotencyKey(userId, effectiveKey);
    if (existingTx.isEmpty()) {
      return Optional.empty();
    }

    WalletTransaction tx = existingTx.get();
    Instant cutoff = Instant.now().minus(IDEMPOTENCY_TTL_HOURS, ChronoUnit.HOURS);
    if (!tx.getCreatedAt().isAfter(cutoff)) {
      throw new IllegalArgumentException(
          "La clé d'idempotence a expiré (durée de validité : 24 heures). Veuillez renouveler l'opération avec une nouvelle clé.");
    }

    if (log.isInfoEnabled()) {
      log.info(
          "Idempotent reload replayed for user {} with key {}: txRef={}",
          userId,
          effectiveKey,
          tx.getTransactionReference());
    }
    return Optional.of(doGetWallet(userId));
  }

  private void verifyWeeklyReloadLimit(String userId, BigDecimal amount) {
    BigDecimal remainingLimit = getWeeklyReloadRemaining(userId);
    if (amount.compareTo(remainingLimit) > 0) {
      throw new IllegalArgumentException(
          "Plafond hebdomadaire de rechargement dépassé. Montant disponible sur 7 jours glissants : "
              + remainingLimit
              + " € (maximum : "
              + MAX_WEEKLY_RELOAD_AMOUNT
              + " €).");
    }
  }

  /** Debits the citizen wallet for in-store or click & collect purchases (SLE-18). */
  @Override
  public WalletSnapshot debit(String userId, DebitWalletCommand command) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(() -> doDebit(userId, command))
        : doDebit(userId, command);
  }

  private WalletSnapshot doDebit(String userId, DebitWalletCommand command) {
    BigDecimal amount = command.amount().setScale(2, RoundingMode.HALF_UP);
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Le montant du débit doit être supérieur à zéro.");
    }

    // Debit the wallet with row-level pessimistic locking
    Wallet wallet = getOrCreateWalletEntityForUpdate(userId);
    BigDecimal newBalance = wallet.debit(amount);
    Wallet savedWallet = walletPort.save(wallet);

    String txRef = generateReference("WTX-");
    String description =
        (command.description() != null && !command.description().isBlank())
            ? command.description().trim()
            : ("Achat chez " + (command.storeName() != null ? command.storeName() : "commerçant"));

    WalletTransaction tx =
        WalletTransaction.builder()
            .uid(UUID.randomUUID())
            .wallet(savedWallet)
            .userId(userId.trim())
            .transactionReference(txRef)
            .amount(amount)
            .type(WalletTransactionType.DEBIT)
            .status("SUCCESS")
            .storeUid(command.storeUid())
            .storeName(command.storeName())
            .orderReference(command.orderReference())
            .description(description)
            .balanceAfter(newBalance)
            .createdAt(Instant.now())
            .build();
    walletTransactionPort.save(tx);

    if (log.isInfoEnabled()) {
      log.info(
          "Wallet successfully debited: userId={}, amount={} EUR, store='{}', newBalance={} EUR, txRef={}",
          userId,
          amount,
          command.storeName(),
          newBalance,
          txRef);
    }

    return new WalletSnapshot(savedWallet, null);
  }

  @Override
  public List<WalletTransaction> findTransactionsByUser(String userId) {
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> walletTransactionPort.findByUserIdOrderByCreatedAtDesc(trimmed))
        : walletTransactionPort.findByUserIdOrderByCreatedAtDesc(trimmed);
  }

  @Override
  public DomainPage<WalletTransaction> findTransactionsByUser(
      String userId, DomainPageRequest pageRequest) {
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> walletTransactionPort.findByUserIdOrderByCreatedAtDesc(trimmed, pageRequest))
        : walletTransactionPort.findByUserIdOrderByCreatedAtDesc(trimmed, pageRequest);
  }

  private String generateReference(String prefix) {
    return prefix
        + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
  }

  private void validateReloadAmount(BigDecimal amount) {
    if (amount == null) {
      throw new IllegalArgumentException("Le montant de rechargement est obligatoire.");
    }
    if (amount.compareTo(MIN_RELOAD_AMOUNT) < 0) {
      throw new IllegalArgumentException(
          "Le montant minimum de rechargement est de " + MIN_RELOAD_AMOUNT + " €.");
    }
    if (amount.compareTo(MAX_RELOAD_AMOUNT) > 0) {
      throw new IllegalArgumentException(
          "Le montant maximum de rechargement est de " + MAX_RELOAD_AMOUNT + " €.");
    }
  }
}
