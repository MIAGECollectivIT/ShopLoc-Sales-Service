package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** Pure domain summary of a promotional store offer applied to an order. */
public record AppliedOffer(
    UUID offerUid,
    UUID storeUid,
    String title,
    String offerType,
    BigDecimal discountAmount,
    UUID freeProductUid,
    String freeProductName,
    UUID targetProductUid,
    String targetProductName) {}
