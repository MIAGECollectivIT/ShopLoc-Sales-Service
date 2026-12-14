package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.Money;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase.MerchantStoreOrder;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase.StoreOrderItem;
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

  public static MerchantStoreOrder toMerchantResponse(
      Order order, UUID storeUid, OrderStorePickup pickup) {
    List<OrderItem> storeItems = extractStoreItems(order, storeUid);
    if (storeItems.isEmpty()) {
      return null;
    }

    List<StoreOrderItem> itemDtos = new ArrayList<>(storeItems.size());
    String curr = order.getCurrency() != null ? order.getCurrency() : Money.DEFAULT_CURRENCY;
    Money subtotal = Money.zero(curr);
    int itemCount = 0;

    for (OrderItem item : storeItems) {
      StoreOrderItem dto = mapOrderItem(item);
      subtotal = subtotal.add(new Money(dto.totalPrice(), curr));
      itemCount += dto.quantity();
      itemDtos.add(dto);
    }

    String storeName = resolvePickupStoreName(pickup, storeItems, storeUid);
    String effectivePickupStatus = resolveEffectivePickupStatus(order, pickup);
    Instant pickedUpAt = resolvePickedUpAt(order, pickup);

    return new MerchantStoreOrder(
        order.getUid(),
        order.getOrderReference(),
        storeUid,
        storeName,
        order.getClientCode(),
        order.getCustomerEmail(),
        order.getStatus().name(),
        effectivePickupStatus,
        subtotal.amount(),
        itemCount,
        itemDtos,
        order.getCreatedAt(),
        pickup != null ? pickup.getPickupDeadline() : null,
        pickup != null ? pickup.getValidatedAt() : null,
        pickedUpAt);
  }

  private static StoreOrderItem mapOrderItem(OrderItem item) {
    BigDecimal lineTotal = Objects.requireNonNullElse(item.getTotalPrice(), BigDecimal.ZERO);
    int qty = Objects.requireNonNullElse(item.getQuantity(), 0);
    OrderItemType type = Objects.requireNonNullElse(item.getItemType(), OrderItemType.PRODUCT);
    int pointsCost = Objects.requireNonNullElse(item.getPointsCost(), 0);

    return new StoreOrderItem(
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

  public static List<MerchantStoreOrder> toSortedMerchantResponses(
      List<Order> orders,
      UUID storeUid,
      Map<Long, OrderStorePickup> pickupByOrderId,
      String statusFilter) {
    String normalizedFilter =
        (statusFilter != null && !statusFilter.isBlank())
            ? statusFilter.trim().toUpperCase(Locale.ROOT)
            : null;

    List<MerchantStoreOrder> responses = new ArrayList<>();
    for (Order order : orders) {
      MerchantStoreOrder dto =
          toMerchantResponse(order, storeUid, pickupByOrderId.get(order.getId()));
      if (dto != null
          && (normalizedFilter == null || normalizedFilter.equals(dto.pickupStatus()))) {
        responses.add(dto);
      }
    }
    responses.sort(resolveComparator(normalizedFilter));
    return responses;
  }

  private static Comparator<MerchantStoreOrder> resolveComparator(String normalizedFilter) {
    if (StorePickupStatus.PENDING_PREPARATION.name().equals(normalizedFilter)) {
      return Comparator.comparing(
          MerchantStoreOrder::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));
    }
    if (StorePickupStatus.READY_FOR_PICKUP.name().equals(normalizedFilter)) {
      return Comparator.comparing(
          MerchantStoreOrder::pickupDeadline, Comparator.nullsLast(Comparator.naturalOrder()));
    }
    return Comparator.comparing(
        MerchantStoreOrder::createdAt, Comparator.nullsLast(Comparator.reverseOrder()));
  }
}
