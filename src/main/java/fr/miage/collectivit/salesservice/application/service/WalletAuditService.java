package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Audit service recording transaction attempts and failures (SLE-15, SLE-18) in an isolated
 * transaction boundary (REQUIRES_NEW) to preserve audit trails even during rollbacks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@SuppressWarnings({
  "PMD.LawOfDemeter",
  "PMD.AvoidDuplicateLiterals",
  "PMD.AvoidCatchingGenericException"
})
public class WalletAuditService {

  private static final int MAX_REASON_LENGTH = 200;

  private final WalletPersistencePort walletPort;
  private final WalletTransactionPersistencePort walletTransactionPort;

  /** Records a failed reload attempt with status 'FAILED' in an independent transaction. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailedReload(String userId, BigDecimal amount, String failureReason) {
    try {
      String trimmedUserId = userId.trim();
      Wallet wallet =
          walletPort
              .findByUserId(trimmedUserId)
              .orElseGet(
                  () ->
                      walletPort.save(
                          Wallet.builder()
                              .uid(UUID.randomUUID())
                              .userId(trimmedUserId)
                              .balance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                              .currency("EUR")
                              .createdAt(Instant.now())
                              .updatedAt(Instant.now())
                              .build()));

      String txRef =
          "WTX-FAIL-"
              + UUID.randomUUID()
                  .toString()
                  .replace("-", "")
                  .substring(0, 10)
                  .toUpperCase(Locale.ROOT);

      String cleanReason =
          (failureReason != null && !failureReason.isBlank())
              ? failureReason.trim()
              : "Refus autorisation bancaire";

      if (cleanReason.length() > MAX_REASON_LENGTH) {
        cleanReason = cleanReason.substring(0, MAX_REASON_LENGTH - 3) + "...";
      }

      WalletTransaction failedTx =
          WalletTransaction.builder()
              .uid(UUID.randomUUID())
              .wallet(wallet)
              .userId(trimmedUserId)
              .transactionReference(txRef)
              .amount(amount)
              .type(WalletTransactionType.TOPUP)
              .status("FAILED")
              .description("Échec rechargement carte bancaire (" + cleanReason + ")")
              .balanceAfter(wallet.getBalance())
              .createdAt(Instant.now())
              .build();

      walletTransactionPort.save(failedTx);

      if (log.isWarnEnabled()) {
        log.warn(
            "Recorded failed wallet reload: userId={}, amount={} EUR, txRef={}, reason='{}'",
            trimmedUserId,
            amount,
            txRef,
            cleanReason);
      }
    } catch (RuntimeException ex) {
      if (log.isErrorEnabled()) {
        log.error("Failed to record wallet reload failure audit log: {}", ex.getMessage(), ex);
      }
    }
  }
}
