package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pure domain result of a loyalty hold reservation. */
public record LoyaltyHoldResult(
    UUID uid,
    String orderReference,
    String userId,
    BigDecimal totalPoints,
    String status,
    Instant expiresAt,
    List<ReservedGiftItem> items) {

  public record ReservedGiftItem(
      UUID storeUid, UUID giftUid, String giftName, int unitPointsCost, int quantity) {}
}
