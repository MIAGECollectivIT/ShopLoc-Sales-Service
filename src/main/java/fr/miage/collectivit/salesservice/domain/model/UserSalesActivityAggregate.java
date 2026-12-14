package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Pure domain summary of anonymized user wallet balance and last purchase date (SLE-66). */
public record UserSalesActivityAggregate(
    String userHash, BigDecimal walletBalanceEur, LocalDate lastPurchaseDate) {}

