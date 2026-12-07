package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort.OrderReadyNotification;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort.ReadyItem;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import fr.miage.collectivit.salesservice.dto.MerchantStoreOrderResponse;
import fr.miage.collectivit.salesservice.dto.OrderItemResponse;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages per-store Click & Collect order preparation, mandatory pickup deadline assignment, and
 * in-store pickup confirmation (SRP — SLE-52 / SLE-279).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@SuppressWarnings({
  "PMD.LawOfDemeter",
  "PMD.CouplingBetweenObjects",
  "PMD.GodClass",
  "PMD.TooManyMethods"
})
public class MerchantOrderPickupService {

  private final OrderPersistencePort orderPort;
  private final OrderStorePickupPersistencePort orderStorePickupPort;
  private final OrderPickupNotificationService notificationService;
  private final ApplicationEventPublisherPort eventPublisherPort;

  @Transactional(readOnly = true)
  public List<MerchantStoreOrderResponse> getStoreOrders(UUID storeUid, String statusFilter) {
    if (storeUid == null) {
      throw new IllegalArgumentException("L'identifiant du commerce est obligatoire.");
    }
    List<Order> orders = orderPort.findSettledOrdersByStoreUid(storeUid);
    if (orders.isEmpty()) {
      return List.of();
    }
    Map<Long, OrderStorePickup> pickupByOrderId = loadPickupsMap(orders, storeUid);
    return MerchantStoreOrderMapper.toSortedMerchantResponses(
        orders, storeUid, pickupByOrderId, statusFilter);
  }

  @Transactional
  public MerchantStoreOrderResponse validateStoreOrderReady(
      UUID storeUid, String orderIdentifier, Instant pickupDeadline) {
    Instant now = Instant.now();
    validateReadyInputs(storeUid, pickupDeadline, now);

    Order order = resolvePaidOrder(orderIdentifier, false);
    List<OrderItem> storeItems = requireStoreItems(order, storeUid);
    String storeName = MerchantStoreOrderMapper.resolveStoreName(storeItems, storeUid);

    Optional<OrderStorePickup> existingOpt = findExistingStorePickup(order, storeUid);
    if (existingOpt.isPresent() && existingOpt.get().isPickedUp()) {
      throw new IllegalStateException(
          "Les articles de ce commerce ont déjà été retirés par le client.");
    }

    boolean isDeadlineUpdate = existingOpt.isPresent() && existingOpt.get().isReadyForPickup();
    OrderStorePickup pickup =
        existingOpt.orElseGet(
            () ->
                OrderStorePickup.builder()
                    .uid(UUID.randomUUID())
                    .order(order)
                    .storeUid(storeUid)
                    .createdAt(now)
                    .build());
    pickup.markReady(storeName, pickupDeadline, now);

    OrderStorePickup savedPickup = orderStorePickupPort.save(pickup);
    MerchantStoreOrderResponse response =
        MerchantStoreOrderMapper.toMerchantResponse(order, storeUid, savedPickup);

    notificationService.recordCustomerNotification(
        order, storeUid, storeName, pickupDeadline, isDeadlineUpdate);

    List<ReadyItem> readyItems =
        response.items() == null
            ? List.of()
            : response.items().stream().map(MerchantOrderPickupService::toReadyItem).toList();
    eventPublisherPort.publishOrderReadyForPickup(
        new OrderReadyNotification(
            order.getOrderReference(),
            order.getCustomerId(),
            order.getCustomerEmail(),
            order.getClientCode(),
            storeUid,
            storeName,
            pickupDeadline,
            response.storeSubtotal(),
            readyItems,
            isDeadlineUpdate));

    return response;
  }

  private static ReadyItem toReadyItem(OrderItemResponse item) {
    return new ReadyItem(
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

  @Transactional
  public MerchantStoreOrderResponse markStoreOrderPickedUp(UUID storeUid, String orderIdentifier) {
    if (storeUid == null) {
      throw new IllegalArgumentException("L'identifiant du commerce est obligatoire.");
    }
    Order order = resolvePaidOrder(orderIdentifier, true);
    requireStoreItems(order, storeUid);

    OrderStorePickup pickup =
        findExistingStorePickup(order, storeUid)
            .filter(p -> !p.isPendingPreparation())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Veuillez d'abord valider la disponibilité et fixer une date limite avant de confirmer le retrait."));

    Instant now = Instant.now();
    if (!pickup.isPickedUp()) {
      pickup.markPickedUp(now);
      pickup = orderStorePickupPort.save(pickup);
    }

    completeGlobalOrderIfAllStoresPickedUp(order, now);
    return MerchantStoreOrderMapper.toMerchantResponse(order, storeUid, pickup);
  }

  private static void validateReadyInputs(UUID storeUid, Instant pickupDeadline, Instant now) {
    if (storeUid == null) {
      throw new IllegalArgumentException("L'identifiant du commerce est obligatoire.");
    }
    if (pickupDeadline == null) {
      throw new IllegalArgumentException("La date et l'heure limite de retrait sont obligatoires.");
    }
    if (!pickupDeadline.isAfter(now)) {
      throw new IllegalArgumentException(
          "La date et l'heure limite de retrait doivent être dans le futur.");
    }
  }

  private Map<Long, OrderStorePickup> loadPickupsMap(List<Order> orders, UUID storeUid) {
    List<Long> orderIds = orders.stream().map(Order::getId).filter(Objects::nonNull).toList();
    if (orderIds.isEmpty()) {
      return Map.of();
    }
    Map<Long, OrderStorePickup> map = new HashMap<>();
    for (OrderStorePickup p : orderStorePickupPort.findByOrderIdInAndStoreUid(orderIds, storeUid)) {
      if (p.getOrder() != null && p.getOrder().getId() != null) {
        map.put(p.getOrder().getId(), p);
      }
    }
    return map;
  }

  private Order resolvePaidOrder(String orderIdentifier, boolean forPickupConfirmation) {
    Order order = resolveOrderOrThrow(orderIdentifier);
    if (forPickupConfirmation && order.getStatus() == OrderStatus.COMPLETED) {
      throw new IllegalStateException("Cette commande est déjà intégralement retirée.");
    }
    if (order.getStatus() != OrderStatus.PAID) {
      throw new IllegalStateException(
          "Action impossible pour une commande au statut " + order.getStatus() + ".");
    }
    return order;
  }

  private static List<OrderItem> requireStoreItems(Order order, UUID storeUid) {
    List<OrderItem> storeItems = MerchantStoreOrderMapper.extractStoreItems(order, storeUid);
    if (storeItems.isEmpty()) {
      throw new OrderNotFoundException(
          "Aucun article de la commande "
              + order.getOrderReference()
              + " n'appartient à ce commerce.");
    }
    return storeItems;
  }

  private Optional<OrderStorePickup> findExistingStorePickup(Order order, UUID storeUid) {
    return order.getId() != null
        ? orderStorePickupPort.findByOrderIdAndStoreUid(order.getId(), storeUid)
        : Optional.empty();
  }

  private void completeGlobalOrderIfAllStoresPickedUp(Order order, Instant now) {
    Set<UUID> distinctOrderStores = order.distinctStoreUids();
    if (order.getId() == null || distinctOrderStores.isEmpty()) {
      return;
    }
    Set<UUID> pickedUpStores =
        orderStorePickupPort.findByOrderId(order.getId()).stream()
            .filter(OrderStorePickup::isPickedUp)
            .map(OrderStorePickup::getStoreUid)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

    if (pickedUpStores.containsAll(distinctOrderStores)) {
      order.setStatus(OrderStatus.COMPLETED);
      order.setUpdatedAt(now);
      orderPort.save(order);
      if (log.isInfoEnabled()) {
        log.info(
            "All {} store(s) picked up for order {}; global order transitioned to COMPLETED.",
            distinctOrderStores.size(),
            order.getOrderReference());
      }
    }
  }

  private Order resolveOrderOrThrow(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("La référence de commande est obligatoire.");
    }
    String trimmed = identifier.trim();
    try {
      Optional<Order> byUid = orderPort.findByUid(UUID.fromString(trimmed));
      if (byUid.isPresent()) {
        return byUid.get();
      }
    } catch (IllegalArgumentException ignored) {
      // Fallback to reference lookup
    }
    return orderPort
        .findByOrderReference(trimmed)
        .orElseThrow(
            () -> new OrderNotFoundException("Commande introuvable pour la référence " + trimmed));
  }
}
