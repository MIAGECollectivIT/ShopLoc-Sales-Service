package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Summary of a promotional store offer automatically applied to a cart/order (SLE-61). */
public record AppliedOfferDto(
    UUID offerUid,
    UUID storeUid,
    String title,
    String offerType,
    BigDecimal discountAmount,
    UUID freeProductUid,
    String freeProductName,
    UUID targetProductUid,
    String targetProductName) {

  public AppliedOfferDto(
      UUID offerUid,
      UUID storeUid,
      String title,
      String offerType,
      BigDecimal discountAmount,
      UUID freeProductUid,
      String freeProductName) {
    this(
        offerUid,
        storeUid,
        title,
        offerType,
        discountAmount,
        freeProductUid,
        freeProductName,
        null,
        null);
  }
}
