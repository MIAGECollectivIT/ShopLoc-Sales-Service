package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort.OrderReadyNotification;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort.ReadyItem;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;

/**
 * Manages per-store Click & Collect order preparation, mandatory pickup deadline assignment, and
 * in-store pickup confirmation (SRP — SLE-52 / SLE-279).
 */
@Slf4j
@SuppressWarnings({
  "PMD.LawOfDemeter",
  "PMD.CouplingBetweenObjects",
  "PMD.GodClass",
  "PMD.TooManyMethods"
})
public class MerchantOrderPickupService implements ManageMerchantPickupUseCase {

  private static final String ROLE_ADMIN = "ADMIN";
  private static final String STORE_ID_REQUIRED_MESSAGE =
      "L'identifiant du commerce est obligatoire.";

  private final OrderPersistencePort orderPort;
  private final OrderStorePickupPersistencePort orderStorePickupPort;
  private final ManageOrderNotificationsUseCase notificationService;
  private final ApplicationEventPublisherPort eventPublisherPort;
  private final TransactionPort transactionPort;
  private final StoreGatewayPort storeGatewayPort;

  public MerchantOrderPickupService(
      OrderPersistencePort orderPort,
      OrderStorePickupPersistencePort orderStorePickupPort,
      ManageOrderNotificationsUseCase notificationService,
      ApplicationEventPublisherPort eventPublisherPort) {
    this(orderPort, orderStorePickupPort, notificationService, eventPublisherPort, null, null);
  }

  public MerchantOrderPickupService(
      OrderPersistencePort orderPort,
      OrderStorePickupPersistencePort orderStorePickupPort,
      ManageOrderNotificationsUseCase notificationService,
      ApplicationEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort) {
    this(
        orderPort,
        orderStorePickupPort,
        notificationService,
        eventPublisherPort,
        transactionPort,
        null);
  }

  public MerchantOrderPickupService(
      OrderPersistencePort orderPort,
      OrderStorePickupPersistencePort orderStorePickupPort,
      ManageOrderNotificationsUseCase notificationService,
      ApplicationEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort,
      StoreGatewayPort storeGatewayPort) {
    this.orderPort = orderPort;
    this.orderStorePickupPort = orderStorePickupPort;
    this.notificationService = notificationService;
    this.eventPublisherPort = eventPublisherPort;
    this.transactionPort = transactionPort;
    this.storeGatewayPort = storeGatewayPort;
  }

  @Override
  public void verifyMerchantOwnsStore(UUID storeUid, String callerRole, String rawBearerToken) {
    if (ROLE_ADMIN.equalsIgnoreCase(callerRole)) {
      return;
    }
    if (storeGatewayPort == null) {
      throw new ForbiddenException(
          "Accès refusé : impossible de vérifier l'appartenance du commerce.");
    }
    Set<UUID> ownedStores = storeGatewayPort.getMerchantStoreUids(rawBearerToken);
    if (!ownedStores.contains(storeUid)) {
      throw new ForbiddenException(
          "Accès refusé : vous ne pouvez gérer que les commandes de vos propres commerces.");
    }
  }

  @Override
  public List<MerchantStoreOrder> getStoreOrders(UUID storeUid, String statusFilter) {
    if (storeUid == null) {
      throw new IllegalArgumentException(STORE_ID_REQUIRED_MESSAGE);
    }
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> doGetStoreOrders(storeUid, statusFilter))
        : doGetStoreOrders(storeUid, statusFilter);
  }

  private List<MerchantStoreOrder> doGetStoreOrders(UUID storeUid, String statusFilter) {
    List<Order> orders = orderPort.findSettledOrdersByStoreUid(storeUid);
    if (orders.isEmpty()) {
      return List.of();
    }
    Map<Long, OrderStorePickup> pickupByOrderId = loadPickupsMap(orders, storeUid);
    return MerchantStoreOrderMapper.toSortedMerchantResponses(
        orders, storeUid, pickupByOrderId, statusFilter);
  }

  @Override
  public MerchantStoreOrder lookupStoreOrderByPickupCode(UUID storeUid, String pickupCode) {
    if (storeUid == null) {
      throw new IllegalArgumentException(STORE_ID_REQUIRED_MESSAGE);
    }
    if (pickupCode == null || pickupCode.isBlank()) {
      throw new IllegalArgumentException("Le code de retrait est obligatoire.");
    }
    String normalizedCode = pickupCode.trim().toUpperCase(Locale.ROOT);
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> doLookupByPickupCode(storeUid, normalizedCode))
        : doLookupByPickupCode(storeUid, normalizedCode);
  }

  private MerchantStoreOrder doLookupByPickupCode(UUID storeUid, String normalizedCode) {
    OrderStorePickup pickup =
        orderStorePickupPort
            .findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
                storeUid, normalizedCode, StorePickupStatus.READY_FOR_PICKUP)
            .orElseThrow(
                () ->
                    new OrderNotFoundException(
                        "Aucune commande prête à retirer trouvée pour le code "
                            + normalizedCode
                            + "."));
    return MerchantStoreOrderMapper.toMerchantResponse(pickup.getOrder(), storeUid, pickup);
  }

  @Override
  public MerchantStoreOrder validateStoreOrderReady(
      UUID storeUid, String orderIdentifier, Instant pickupDeadline) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(
            () -> doValidateStoreOrderReady(storeUid, orderIdentifier, pickupDeadline))
        : doValidateStoreOrderReady(storeUid, orderIdentifier, pickupDeadline);
  }

  private MerchantStoreOrder doValidateStoreOrderReady(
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
    if (pickup.getPickupCode() == null || pickup.getPickupCode().isBlank()) {
      pickup.setPickupCode(generateUniquePickupCode(storeUid));
    }
    pickup.markReady(storeName, pickupDeadline, now);

    OrderStorePickup savedPickup = orderStorePickupPort.save(pickup);
    MerchantStoreOrder response =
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

  private String generateUniquePickupCode(UUID storeUid) {
    for (int attempt = 0; attempt < 20; attempt++) {
      String candidate = OrderStorePickup.generatePickupCode();
      if (!orderStorePickupPort.existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
          storeUid, candidate, StorePickupStatus.READY_FOR_PICKUP)) {
        return candidate;
      }
    }
    throw new IllegalStateException(
        "Impossible de générer un code de retrait unique pour ce commerce.");
  }

  private static ReadyItem toReadyItem(StoreOrderItem item) {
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

  @Override
  public MerchantStoreOrder markStoreOrderPickedUp(
      UUID storeUid, String orderIdentifier, String pickupCode) {
    if (storeUid == null) {
      throw new IllegalArgumentException(STORE_ID_REQUIRED_MESSAGE);
    }
    return transactionPort != null
        ? transactionPort.executeInTransaction(
            () -> doMarkStoreOrderPickedUp(storeUid, orderIdentifier, pickupCode))
        : doMarkStoreOrderPickedUp(storeUid, orderIdentifier, pickupCode);
  }

  private MerchantStoreOrder doMarkStoreOrderPickedUp(
      UUID storeUid, String orderIdentifier, String pickupCode) {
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
      pickup.verifyPickupCode(pickupCode);
      pickup.markPickedUp(now);
      pickup = orderStorePickupPort.save(pickup);
    }

    completeGlobalOrderIfAllStoresPickedUp(order, now);
    return MerchantStoreOrderMapper.toMerchantResponse(order, storeUid, pickup);
  }

  private static void validateReadyInputs(UUID storeUid, Instant pickupDeadline, Instant now) {
    if (storeUid == null) {
      throw new IllegalArgumentException(STORE_ID_REQUIRED_MESSAGE);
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
      order.transitionTo(OrderStatus.COMPLETED, now);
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
