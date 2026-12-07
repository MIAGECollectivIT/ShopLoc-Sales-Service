package fr.miage.collectivit.salesservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(
    description =
        "Merchant-scoped view of a Click & Collect order restricted strictly to the merchant's store")
@SuppressWarnings("PMD.ExcessiveParameterList")
public record MerchantStoreOrderResponse(
    @Schema(description = "Order public UUID") UUID orderUid,
    @Schema(description = "Human-readable order reference", example = "CMD-CC-20261207-1000")
        String orderReference,
    @Schema(description = "Store public UUID") UUID storeUid,
    @Schema(description = "Store display name") String storeName,
    @Schema(description = "Customer 7-char loyalty code", example = "ABC1234") String clientCode,
    @Schema(description = "Global order payment status", example = "PAID") String orderStatus,
    @Schema(description = "Per-store preparation/pickup status", example = "PENDING_PREPARATION")
        String pickupStatus,
    @Schema(description = "Subtotal for this store only in EUR", example = "12.50")
        BigDecimal storeSubtotal,
    @Schema(description = "Total quantity of items for this store", example = "3")
        Integer storeItemCount,
    @Schema(description = "Line items belonging strictly to this store")
        List<OrderItemResponse> items,
    @Schema(description = "Order creation timestamp") Instant createdAt,
    @Schema(description = "Pickup deadline fixed by the merchant") Instant pickupDeadline,
    @Schema(description = "Timestamp when merchant validated readiness") Instant validatedAt,
    @Schema(description = "Timestamp when customer collected the order") Instant pickedUpAt) {}
