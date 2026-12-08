package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderDetails;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderItemDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Order response representation")
@SuppressWarnings("PMD.ExcessiveParameterList")
public record OrderResponse(
    @Schema(
            description = "Order public unique UUID identifier",
            example = "668aacbd-d4bb-44e1-a23f-bbc2186ffef1")
        UUID uid,
    @Schema(description = "Unique human-readable order reference", example = "CMD-CC-20261110-8472")
        String orderReference,
    @Schema(description = "Customer user identifier if authenticated", example = "user-123")
        String customerId,
    @Schema(description = "Customer email address", example = "client@example.com")
        String customerEmail,
    @Schema(description = "Customer client code", example = "CLI-99482") String clientCode,
    @Schema(description = "Locked total amount in euros", example = "42.50") BigDecimal totalAmount,
    @Schema(description = "Currency ISO code", example = "EUR") String currency,
    @Schema(description = "Current order status", example = "PENDING_PAYMENT") String status,
    @Schema(description = "Lock expiration timestamp") Instant expiresAt,
    @Schema(description = "Creation timestamp") Instant createdAt,
    @Schema(description = "Breakdown summaries per merchant store")
        List<OrderStoreSummaryResponse> storeSummaries,
    @Schema(description = "All order items") List<OrderItemResponse> items,
    @Schema(description = "Receipt email transmission timestamp if sent") Instant receiptSentAt,
    @Schema(description = "Order last update timestamp") Instant updatedAt,
    @Schema(description = "Total loyalty points pending debit for gift items", example = "150")
        Integer totalPointsCost,
    @Schema(description = "Total promotional discount applied in euros", example = "5.00")
        BigDecimal discountAmount,
    @Schema(description = "Promotional store offers applied to this order")
        List<AppliedOfferDto> appliedOffers) {

  public OrderResponse(
      UUID uid,
      String orderReference,
      String customerId,
      String customerEmail,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      String status,
      Instant expiresAt,
      Instant createdAt,
      List<OrderStoreSummaryResponse> storeSummaries,
      List<OrderItemResponse> items,
      Instant receiptSentAt,
      Instant updatedAt,
      Integer totalPointsCost) {
    this(
        uid,
        orderReference,
        customerId,
        customerEmail,
        clientCode,
        totalAmount,
        currency,
        status,
        expiresAt,
        createdAt,
        storeSummaries,
        items,
        receiptSentAt,
        updatedAt,
        totalPointsCost,
        BigDecimal.ZERO,
        List.of());
  }

  public OrderResponse(
      UUID uid,
      String orderReference,
      String customerId,
      String customerEmail,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      String status,
      Instant expiresAt,
      Instant createdAt,
      List<OrderStoreSummaryResponse> storeSummaries,
      List<OrderItemResponse> items,
      Instant receiptSentAt,
      Instant updatedAt) {
    this(
        uid,
        orderReference,
        customerId,
        customerEmail,
        clientCode,
        totalAmount,
        currency,
        status,
        expiresAt,
        createdAt,
        storeSummaries,
        items,
        receiptSentAt,
        updatedAt,
        0,
        BigDecimal.ZERO,
        List.of());
  }

  public OrderResponse(
      UUID uid,
      String orderReference,
      String customerId,
      String customerEmail,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      String status,
      Instant expiresAt,
      Instant createdAt,
      List<OrderStoreSummaryResponse> storeSummaries,
      List<OrderItemResponse> items,
      Instant receiptSentAt) {
    this(
        uid,
        orderReference,
        customerId,
        customerEmail,
        clientCode,
        totalAmount,
        currency,
        status,
        expiresAt,
        createdAt,
        storeSummaries,
        items,
        receiptSentAt,
        null,
        0);
  }

  public OrderResponse(
      UUID uid,
      String orderReference,
      String customerId,
      String customerEmail,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      String status,
      Instant expiresAt,
      Instant createdAt,
      List<OrderStoreSummaryResponse> storeSummaries,
      List<OrderItemResponse> items) {
    this(
        uid,
        orderReference,
        customerId,
        customerEmail,
        clientCode,
        totalAmount,
        currency,
        status,
        expiresAt,
        createdAt,
        storeSummaries,
        items,
        null,
        null,
        0);
  }

  public static OrderResponse fromDomain(OrderDetails details) {
    if (details == null) {
      return null;
    }
    List<OrderItemResponse> itemResponses =
        details.items() == null
            ? List.of()
            : details.items().stream().map(OrderResponse::mapItem).toList();
    List<OrderStoreSummaryResponse> summaries =
        details.storeSummaries() == null
            ? List.of()
            : details.storeSummaries().stream()
                .map(
                    s ->
                        new OrderStoreSummaryResponse(
                            s.storeUid(),
                            s.storeName(),
                            s.subtotal(),
                            s.itemCount(),
                            s.items() == null
                                ? List.of()
                                : s.items().stream().map(OrderResponse::mapItem).toList(),
                            s.pickupStatus(),
                            s.pickupDeadline(),
                            s.pickupCode(),
                            s.validatedAt(),
                            s.pickedUpAt()))
                .toList();
    List<AppliedOfferDto> offers =
        details.appliedOffers() == null
            ? List.of()
            : details.appliedOffers().stream()
                .map(
                    o ->
                        new AppliedOfferDto(
                            o.offerUid(),
                            o.storeUid(),
                            o.title(),
                            o.offerType(),
                            o.discountAmount(),
                            o.freeProductUid(),
                            o.freeProductName(),
                            o.targetProductUid(),
                            o.targetProductName()))
                .toList();
    return new OrderResponse(
        details.uid(),
        details.orderReference(),
        details.customerId(),
        details.customerEmail(),
        details.clientCode(),
        details.totalAmount(),
        details.currency(),
        details.status(),
        details.expiresAt(),
        details.createdAt(),
        summaries,
        itemResponses,
        details.receiptSentAt(),
        details.updatedAt(),
        details.totalPointsCost(),
        details.discountAmount(),
        offers);
  }

  private static OrderItemResponse mapItem(OrderItemDetails item) {
    return new OrderItemResponse(
        item.uid(),
        item.storeUid(),
        item.storeName(),
        item.productUid(),
        item.productName(),
        item.unitPrice(),
        item.quantity(),
        item.totalPrice(),
        item.itemType(),
        item.pointsCost());
  }
}
