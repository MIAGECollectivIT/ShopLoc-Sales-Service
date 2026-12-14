package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.AppliedOffer;
import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderItinerary;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Inbound port (Use Case) for Click & Collect order lifecycle management. */
@SuppressWarnings("PMD.TooManyMethods")
public interface ManageOrdersUseCase {

  OfferEvaluation previewOrder(CreateOrderCommand command, String customerId);

  OfferEvaluation previewOrder(
      CreateOrderCommand command, String customerId, String callerBearerToken);

  OrderDetails createOrder(CreateOrderCommand command, String customerId, String customerEmail);

  OrderDetails createOrder(
      CreateOrderCommand command,
      String customerId,
      String customerEmail,
      String authenticatedClientCode);

  OrderDetails createOrder(CreateOrderCommand command, CustomerContext customer);

  record CustomerContext(
      String customerId, String customerEmail, String clientCode, String bearerToken) {}

  List<OrderDetails> getOrders(String callerUserId, String callerRole);

  DomainPage<OrderDetails> getOrders(
      String callerUserId, String callerRole, DomainPageRequest pageRequest);

  OrderDetails getOrderByReference(String identifier);

  Optional<OrderDetails> findOrderDetails(String identifier);

  OrderDetails updateOrderStatus(String identifier, String newStatus);

  void verifyMerchantOwnsOrderStore(OrderDetails order, String rawBearerToken);

  boolean hasCustomerPurchasedInStore(String userId, UUID storeUid);

  boolean hasCustomerPurchasedInStore(String targetUserId, UUID storeUid, CallerContext caller);

  List<UUID> getCustomerPurchasedStoreUids(String userId);

  List<UUID> getCustomerPurchasedStoreUids(String targetUserId, CallerContext caller);

  Optional<Order> resolveDomainOrder(String identifier);

  void verifyOrderPaymentSettled(String orderReference);

  void markReceiptSent(String orderReference);

  void expirePendingOrders();

  OrderDetails getOrderByReferenceForCaller(String identifier, CallerContext caller);

  OrderItinerary getOrderItinerary(
      String reference, ItineraryCommand command, CallerContext caller);

  OrderDetails updateOrderStatus(String reference, String newStatus, CallerContext caller);

  ReceiptDocument downloadOrderReceipt(String identifier, CallerContext caller);

  ResendReceiptResult resendOrderReceipt(String identifier, CallerContext caller);

  record CallerContext(String role, String userId, String rawBearerToken) {
    public CallerContext(String role, String userId) {
      this(role, userId, null);
    }
  }

  record ItineraryCommand(
      Double originLatitude,
      Double originLongitude,
      String originAddress,
      String transportMode,
      Instant departureTime) {}

  record ReceiptDocument(byte[] pdfBytes, String filename) {}

  record ResendReceiptResult(boolean success, String orderReference) {}

  record CreateOrderCommand(List<OrderItemCommand> items, String customerEmail) {}

  record OrderItemCommand(
      UUID storeUid,
      String storeName,
      UUID productUid,
      String productName,
      BigDecimal unitPrice,
      Integer quantity,
      OrderItemType itemType) {

    public OrderItemCommand(
        UUID storeUid,
        String storeName,
        UUID productUid,
        String productName,
        BigDecimal unitPrice,
        Integer quantity) {
      this(storeUid, storeName, productUid, productName, unitPrice, quantity, null);
    }

    public OrderItemType resolvedItemType() {
      return itemType != null ? itemType : OrderItemType.PRODUCT;
    }
  }

  @SuppressWarnings("PMD.ExcessiveParameterList")
  record OrderDetails(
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
      List<OrderStoreSummary> storeSummaries,
      List<OrderItemDetails> items,
      Instant receiptSentAt,
      Instant updatedAt,
      Integer totalPointsCost,
      BigDecimal discountAmount,
      List<AppliedOffer> appliedOffers) {}

  record OrderStoreSummary(
      UUID storeUid,
      String storeName,
      BigDecimal subtotal,
      int itemCount,
      List<OrderItemDetails> items,
      String pickupStatus,
      Instant pickupDeadline,
      String pickupCode,
      Instant validatedAt,
      Instant pickedUpAt) {

    public OrderStoreSummary(
        UUID storeUid,
        String storeName,
        BigDecimal subtotal,
        int itemCount,
        List<OrderItemDetails> items,
        String pickupStatus,
        Instant pickupDeadline,
        Instant validatedAt,
        Instant pickedUpAt) {
      this(
          storeUid,
          storeName,
          subtotal,
          itemCount,
          items,
          pickupStatus,
          pickupDeadline,
          null,
          validatedAt,
          pickedUpAt);
    }
  }

  record OrderItemDetails(
      UUID uid,
      UUID storeUid,
      String storeName,
      UUID productUid,
      String productName,
      BigDecimal unitPrice,
      Integer quantity,
      BigDecimal totalPrice,
      OrderItemType itemType,
      Integer pointsCost) {}
}
