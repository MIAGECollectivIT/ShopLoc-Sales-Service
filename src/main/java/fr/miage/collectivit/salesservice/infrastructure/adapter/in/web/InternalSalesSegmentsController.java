package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.port.in.ResolveSalesSegmentsUseCase;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal segmentation endpoints consumed by Users Service & Loyalty Service for promotional
 * campaign audience resolution (SLE-345).
 */
@RestController
@RequestMapping("/v1/sales/internal/segments")
@RequiredArgsConstructor
@Tag(
    name = "Internal Sales Segments",
    description = "Résolution de segments d'usagers depuis les ventes et commandes")
public class InternalSalesSegmentsController {

  private final ResolveSalesSegmentsUseCase salesSegmentsService;

  @GetMapping("/store-customers/{storeUid}")
  @RequiresRole({UserRole.ADMIN})
  @Operation(summary = "Lister les clients ayant effectué un achat chez un commerce")
  public ResponseEntity<List<String>> getStoreCustomers(@PathVariable UUID storeUid) {
    return ResponseEntity.ok(salesSegmentsService.getStoreCustomerIds(storeUid));
  }

  @GetMapping("/active-since")
  @RequiresRole({UserRole.ADMIN})
  @Operation(summary = "Lister les usagers actifs sur les X derniers jours")
  public ResponseEntity<List<String>> getActiveUsersSince(
      @RequestParam(defaultValue = "30") int days) {
    return ResponseEntity.ok(salesSegmentsService.getActiveUserIdsSinceDays(days));
  }

  @GetMapping("/purchase-counts")
  @RequiresRole({UserRole.ADMIN})
  @Operation(
      summary = "Lister les usagers dont le nombre d'achats récents est compris dans une plage")
  public ResponseEntity<List<String>> getUsersByPurchaseCount(
      @RequestParam(defaultValue = "15") int days,
      @RequestParam(defaultValue = "3") int minCount,
      @RequestParam(defaultValue = "4") int maxCount) {
    return ResponseEntity.ok(
        salesSegmentsService.getUserIdsWithPurchaseCountBetween(days, minCount, maxCount));
  }
}
