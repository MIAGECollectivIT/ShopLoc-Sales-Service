package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** Pure domain representation of a store's loyalty earn rate. */
public record MerchantLoyaltyRate(
    UUID storeUid, BigDecimal euroAmount, BigDecimal pointsReward, boolean isCustom) {}
