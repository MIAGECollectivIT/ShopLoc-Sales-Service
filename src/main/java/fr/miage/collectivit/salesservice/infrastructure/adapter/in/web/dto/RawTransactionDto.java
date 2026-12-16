package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Raw per-store transaction DTO exposed to Observability Service for CSV export (SLE-66). */
public record RawTransactionDto(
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
