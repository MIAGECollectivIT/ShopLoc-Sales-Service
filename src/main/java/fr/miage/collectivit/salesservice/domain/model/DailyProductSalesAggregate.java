package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Pure domain models for anonymized daily product sales aggregates (SLE-65). */
public record DailyProductSalesAggregate(
    UUID storeUid,
    LocalDate metricDate,
    UUID productUid,
    String productName,
    long quantitySold,
    BigDecimal revenueEur) {

  public record AnonymizedProductSaleRow(
      UUID storeUid,
      UUID productUid,
      String productName,
      Instant createdAt,
      long quantity,
      BigDecimal totalPrice) {}
}
