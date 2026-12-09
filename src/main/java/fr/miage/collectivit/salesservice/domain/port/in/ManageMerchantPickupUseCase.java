package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Inbound port (Use Case) for per-store merchant Click & Collect pickup management. */
public interface ManageMerchantPickupUseCase {

  List<MerchantStoreOrder> getStoreOrders(UUID storeUid, String statusFilter);

  MerchantStoreOrder lookupStoreOrderByPickupCode(UUID storeUid, String pickupCode);

  MerchantStoreOrder validateStoreOrderReady(
      UUID storeUid, String orderIdentifier, Instant pickupDeadline);

  MerchantStoreOrder markStoreOrderPickedUp(
      UUID storeUid, String orderIdentifier, String pickupCode);

  void verifyMerchantOwnsStore(UUID storeUid, String callerRole, String rawBearerToken);

  @SuppressWarnings("PMD.ExcessiveParameterList")
  record MerchantStoreOrder(
      UUID orderUid,
      String orderReference,
      UUID storeUid,
      String storeName,
      String clientCode,
      String customerEmail,
      String orderStatus,
      String pickupStatus,
      BigDecimal storeSubtotal,
      Integer storeItemCount,
      List<StoreOrderItem> items,
      Instant createdAt,
      Instant pickupDeadline,
      Instant validatedAt,
      Instant pickedUpAt) {}

  record StoreOrderItem(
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
