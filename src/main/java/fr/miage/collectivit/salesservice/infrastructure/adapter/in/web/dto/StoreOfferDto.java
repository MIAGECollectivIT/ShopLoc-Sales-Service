package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Promotional store offer representation fetched from Store Service (SLE-61). */
public record StoreOfferDto(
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
