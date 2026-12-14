package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Strictly anonymized user wallet balance and last purchase date for Observability Service CSV
 * export (SLE-66).
 */
public record UserSalesActivityDto(
    String userHash, BigDecimal walletBalanceEur, LocalDate lastPurchaseDate) {}

