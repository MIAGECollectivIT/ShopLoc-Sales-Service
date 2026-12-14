package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Pure domain representation of a store promotional offer. */
public record StoreOffer(
    UUID uid,
    UUID storeUid,
    String title,
    String description,
    String offerType,
    BigDecimal discountValue,
    UUID freeProductUid,
    String freeProductName,
    Integer freeProductStock,
    UUID targetProductUid,
    String targetProductName,
    BigDecimal minCartAmount,
    Integer minItemsCount,
    String targetProfile,
    boolean active,
    Instant startsAt,
    Instant endsAt) {}
