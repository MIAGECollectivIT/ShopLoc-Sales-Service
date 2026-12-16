package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Raw per-store transaction line for admin CSV export (SLE-66). A multi-store Click &amp; Collect
 * order produces one line per store sharing the same {@code transactionReference}.
 */
public record RawTransactionLine(
    String transactionReference,
    Instant timestampUtc,
    String channel,
    UUID storeUid,
    String storeName,
    BigDecimal amountEur,
    String currency,
    int itemsCount,
    int pointsCost,
    BigDecimal pointsEarned,
    String paymentMethod,
    String status,
    String userHash) {}
