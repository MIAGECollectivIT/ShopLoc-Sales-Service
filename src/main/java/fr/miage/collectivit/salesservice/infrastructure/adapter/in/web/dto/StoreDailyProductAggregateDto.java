package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Strictly anonymized daily product sales aggregate per store for Observability Service decision
 * support analytics (SLE-65).
 */
public record StoreDailyProductAggregateDto(
    UUID storeUid,
    LocalDate metricDate,
    UUID productUid,
    String productName,
    long quantitySold,
    BigDecimal revenueEur) {}

