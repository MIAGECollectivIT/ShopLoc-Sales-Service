package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Store level breakdown summary for multi-store click and collect orders")
public record OrderStoreSummaryResponse(
    @Schema(
            description = "Store public UUID identifier",
            example = "11111111-1111-1111-1111-111111111111")
        UUID storeUid,
    @Schema(description = "Store name", example = "Boulangerie Le Moulin de Lille")
        String storeName,
    @Schema(description = "Subtotal for this store in euros", example = "4.50") BigDecimal subtotal,
    @Schema(description = "Number of items ordered for this store", example = "2")
        Integer itemCount,
    @Schema(description = "Line items belonging to this store") List<OrderItemResponse> items,
    @Schema(description = "Per-store pickup preparation status", example = "READY_FOR_PICKUP")
        String pickupStatus,
    @Schema(description = "Pickup deadline timestamp fixed by the merchant") Instant pickupDeadline,
    @Schema(
            description = "6-character pickup validation code for customer presentation",
            example = "AB12CD")
        String pickupCode,
    @Schema(description = "Timestamp when the merchant validated preparation") Instant validatedAt,
    @Schema(description = "Timestamp when the customer collected items") Instant pickedUpAt) {

  public OrderStoreSummaryResponse(
      UUID storeUid,
      String storeName,
      BigDecimal subtotal,
      Integer itemCount,
      List<OrderItemResponse> items) {
    this(storeUid, storeName, subtotal, itemCount, items, null, null, null, null, null);
  }
}
