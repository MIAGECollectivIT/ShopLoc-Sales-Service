package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.port.in.GetDailyProductSalesUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.GetRawTransactionsUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.GetUserSalesActivityUseCase;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.RawTransactionDto;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.StoreDailyProductAggregateDto;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.UserSalesActivityDto;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal analytics endpoint exposing strictly anonymized daily product sales aggregates per store
 * for Observability Service decision support synchronization (SLE-65).
 */
@RestController
@RequestMapping("/v1/sales/internal/stats")
@RequiredArgsConstructor
@Tag(
    name = "Internal Sales Stats",
    description = "Agrégats anonymisés des ventes produits pour l'Observability Service")
public class InternalSalesStatsController {

  private static final int DEFAULT_LOOKBACK_DAYS = 365;

  private final GetDailyProductSalesUseCase getDailyProductSalesUseCase;
  private final GetUserSalesActivityUseCase getUserSalesActivityUseCase;
  private final GetRawTransactionsUseCase getRawTransactionsUseCase;

  @GetMapping("/products-by-store")
  @RequiresRole(UserRole.ADMIN)
  @Operation(
      summary = "Récupérer les agrégats journaliers anonymisés des ventes par produit",
      description =
          "Retourne les volumes journaliers vendus et le chiffre d'affaires par produit et par "
              + "commerce sans aucune donnée personnelle client (SLE-65).")
  public ResponseEntity<List<StoreDailyProductAggregateDto>> getDailyProductsByStore(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    LocalDate effectiveTo = to != null ? to : LocalDate.now(ZoneOffset.UTC);
    LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(DEFAULT_LOOKBACK_DAYS);
    if (effectiveFrom.isAfter(effectiveTo)) {
      return ResponseEntity.badRequest().build();
    }
    List<StoreDailyProductAggregateDto> dtoList =
        getDailyProductSalesUseCase.getDailyProductSales(effectiveFrom, effectiveTo).stream()
            .map(
                agg ->
                    new StoreDailyProductAggregateDto(
                        agg.storeUid(),
                        agg.metricDate(),
                        agg.productUid(),
                        agg.productName(),
                        agg.quantitySold(),
                        agg.revenueEur()))
            .toList();
    return ResponseEntity.ok(dtoList);
  }

  @GetMapping("/user-activity")
  @RequiresRole(UserRole.ADMIN)
  @Operation(
      summary = "Récupérer les soldes wallet et dates de dernier achat anonymisés (SLE-66)",
      description =
          "Retourne le solde wallet et la date du dernier achat par empreinte SHA-256 sans "
              + "aucune donnée personnelle en clair.")
  public ResponseEntity<List<UserSalesActivityDto>> getUserActivity(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    LocalDate effectiveTo = to != null ? to : LocalDate.now(ZoneOffset.UTC);
    LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(DEFAULT_LOOKBACK_DAYS);
    if (effectiveFrom.isAfter(effectiveTo)) {
      return ResponseEntity.badRequest().build();
    }
    List<UserSalesActivityDto> dtoList =
        getUserSalesActivityUseCase.getUserSalesActivity(effectiveFrom, effectiveTo).stream()
            .map(
                agg ->
                    new UserSalesActivityDto(
                        agg.userHash(), agg.walletBalanceEur(), agg.lastPurchaseDate()))
            .toList();
    return ResponseEntity.ok(dtoList);
  }

  @GetMapping("/raw-transactions")
  @RequiresRole(UserRole.ADMIN)
  @Operation(
      summary = "Récupérer les lignes brutes de transactions par commerce (SLE-66)",
      description =
          "Retourne les transactions Click & Collect et ventes physiques à raison d'une ligne par "
              + "commerce impliqué (même transactionReference pour une commande multi-commerces).")
  public ResponseEntity<List<RawTransactionDto>> getRawTransactions(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    LocalDate effectiveTo = to != null ? to : LocalDate.now(ZoneOffset.UTC);
    LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(DEFAULT_LOOKBACK_DAYS);
    if (effectiveFrom.isAfter(effectiveTo)) {
      return ResponseEntity.badRequest().build();
    }
    List<RawTransactionDto> dtoList =
        getRawTransactionsUseCase.getRawTransactions(effectiveFrom, effectiveTo).stream()
            .map(
                line ->
                    new RawTransactionDto(
                        line.transactionReference(),
                        line.timestampUtc(),
                        line.channel(),
                        line.storeUid(),
                        line.storeName(),
                        line.amountEur(),
                        line.currency(),
                        line.itemsCount(),
                        line.pointsCost(),
                        line.pointsEarned(),
                        line.paymentMethod(),
                        line.status(),
                        line.userHash()))
            .toList();
    return ResponseEntity.ok(dtoList);
  }
}
