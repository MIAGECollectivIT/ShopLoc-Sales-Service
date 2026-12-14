package fr.miage.collectivit.salesservice.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pure domain command for reserving loyalty points and gift stock. */
public record LoyaltyHoldCommand(
    String orderReference, String userId, Instant expiresAt, List<HoldItem> items) {

  public record HoldItem(UUID storeUid, UUID giftUid, Integer quantity) {}
}
