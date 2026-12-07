package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.dto.MerchantStoreOrderResponse;
import fr.miage.collectivit.salesservice.dto.OrderItemResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure mapper converting {@link Order} and {@link OrderStorePickup} entities into merchant-scoped
 * DTOs restricted strictly to a single store (SRP & DRY).
 */
@SuppressWarnings({"PMD.LawOfDemeter", "PMD.AvoidInstantiatingObjectsInLoops"})
public final class MerchantStoreOrderMapper {

  private MerchantStoreOrderMapper() {}

  public static List<OrderItem> extractStoreItems(Order order, UUID storeUid) {
    if (order == null || order.getItems() == null || storeUid == null) {
      return List.of();
    }
    return order.getItems().stream().filter(item -> storeUid.equals(item.getStoreUid())).toList();
  }

  public static String resolveStoreName(List<OrderItem> storeItems, UUID storeUid) {
    for (OrderItem item : storeItems) {
      String name = item.getStoreName();
      if (name != null && !name.isBlank()) {
        return name;
      }
    }
    return "Commerce " + storeUid;
  }

  public static String resolveEffectivePickupStatus(Order order, OrderStorePickup pickup) {
    if (pickup != null && pickup.getStatus() != null) {
      return pickup.getStatus().name();
    }
    if (order.getStatus() == OrderStatus.COMPLETED) {
      return StorePickupStatus.PICKED_UP.name();
    }
    if (order.getStatus() == OrderStatus.PAID) {
      return StorePickupStatus.PENDING_PREPARATION.name();
    }
    return null;
  }

  public static MerchantStoreOrderResponse toMerchantResponse(
      Order order, UUID storeUid, OrderStorePickup pickup) {
    List<OrderItem> storeItems = extractStoreItems(order, storeUid);
    if (storeItems.isEmpty()) {
      return null;
    }

    List<OrderItemResponse> itemDtos = new ArrayList<>(storeItems.size());
    BigDecimal subtotal = BigDecimal.ZERO;
    int itemCount = 0;

    for (OrderItem item : storeItems) {
      OrderItemResponse dto = mapOrderItem(item);
      subtotal = subtotal.add(dto.totalPrice());
      itemCount += dto.quantity();
      itemDtos.add(dto);
    }

    String storeName = resolvePickupStoreName(pickup, storeItems, storeUid);
    String effectivePickupStatus = resolveEffectivePickupStatus(order, pickup);
    Instant pickedUpAt = resolvePickedUpAt(order, pickup);

    return new MerchantStoreOrderResponse(
        order.getUid(),
        order.getOrderReference(),
        storeUid,
        storeName,
        order.getClientCode(),
        order.getStatus().name(),
        effectivePickupStatus,
        subtotal,
        itemCount,
        itemDtos,
        order.getCreatedAt(),
        pickup != null ? pickup.getPickupDeadline() : null,
        pickup != null ? pickup.getValidatedAt() : null,
        pickedUpAt);
  }

  private static OrderItemResponse mapOrderItem(OrderItem item) {
    BigDecimal lineTotal = Objects.requireNonNullElse(item.getTotalPrice(), BigDecimal.ZERO);
    int qty = Objects.requireNonNullElse(item.getQuantity(), 0);
    OrderItemType type = Objects.requireNonNullElse(item.getItemType(), OrderItemType.PRODUCT);
    int pointsCost = Objects.requireNonNullElse(item.getPointsCost(), 0);

    return new OrderItemResponse(
        item.getUid(),
        item.getStoreUid(),
        item.getStoreName(),
        item.getProductUid(),
        item.getProductName(),
        item.getUnitPrice(),
        qty,
        lineTotal,
        type,
        pointsCost);
  }

  private static String resolvePickupStoreName(
      OrderStorePickup pickup, List<OrderItem> storeItems, UUID storeUid) {
    if (pickup != null && pickup.getStoreName() != null && !pickup.getStoreName().isBlank()) {
      return pickup.getStoreName();
    }
    return resolveStoreName(storeItems, storeUid);
  }

  private static Instant resolvePickedUpAt(Order order, OrderStorePickup pickup) {
    if (pickup != null) {
      return pickup.getPickedUpAt();
    }
    return order.getStatus() == OrderStatus.COMPLETED ? order.getUpdatedAt() : null;
  }

  public static List<MerchantStoreOrderResponse> toSortedMerchantResponses(
      List<Order> orders,
      UUID storeUid,
      Map<Long, OrderStorePickup> pickupByOrderId,
      String statusFilter) {
    String normalizedFilter =
        (statusFilter != null && !statusFilter.isBlank())
            ? statusFilter.trim().toUpperCase(Locale.ROOT)
            : null;

    List<MerchantStoreOrderResponse> responses = new ArrayList<>();
    for (Order order : orders) {
      MerchantStoreOrderResponse dto =
          toMerchantResponse(order, storeUid, pickupByOrderId.get(order.getId()));
      if (dto != null
          && (normalizedFilter == null || normalizedFilter.equals(dto.pickupStatus()))) {
        responses.add(dto);
      }
    }
    responses.sort(resolveComparator(normalizedFilter));
    return responses;
  }

  private static Comparator<MerchantStoreOrderResponse> resolveComparator(String normalizedFilter) {
    if (StorePickupStatus.PENDING_PREPARATION.name().equals(normalizedFilter)) {
      return Comparator.comparing(
          MerchantStoreOrderResponse::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));
    }
    if (StorePickupStatus.READY_FOR_PICKUP.name().equals(normalizedFilter)) {
      return Comparator.comparing(
          MerchantStoreOrderResponse::pickupDeadline,
          Comparator.nullsLast(Comparator.naturalOrder()));
    }
    return Comparator.comparing(
        MerchantStoreOrderResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder()));
  }
}
