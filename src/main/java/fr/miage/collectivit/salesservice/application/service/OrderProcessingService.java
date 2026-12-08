package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.exception.StoreServiceUnavailableException;
import fr.miage.collectivit.salesservice.domain.model.AppliedOffer;
import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldCommand;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldCommand.HoldItem;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult.ReservedGiftItem;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation.FreeProductGrant;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation.OfferItemInput;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderItinerary;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.CustomerContext;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.AppliedOfferCodecPort;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyHoldPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.GiftItemBreakdown;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.OrderPaidMessage;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.StoreBreakdown;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.ReceiptGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort.ItineraryRequest;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import lombok.extern.slf4j.Slf4j;

/**
 * Service responsible for processing and managing multi-store click & collect orders, calculating
 * amounts, locking items under PENDING_PAYMENT status, and tracking expiration.
 */
@Slf4j
@SuppressWarnings({
  "PMD.LawOfDemeter",
  "PMD.CouplingBetweenObjects",
  "PMD.ExcessiveImports",
  "PMD.GodClass",
  "PMD.TooManyMethods",
  "PMD.CyclomaticComplexity",
  "PMD.CognitiveComplexity",
  "PMD.NPathComplexity",
  "PMD.AvoidCatchingGenericException"
})
public class OrderProcessingService implements ManageOrdersUseCase {

  public static final Duration DEFAULT_LOCK_DURATION = Duration.ofMinutes(30);
  private static final int SINGLE_ITEM_COUNT = 1;
  private static final String ROLE_ADMIN = "ADMIN";
  private static final String ROLE_CLIENT = "CLIENT";
  private static final String ROLE_MERCHANT = "MERCHANT";

  private final OrderPersistencePort orderRepository;
  private final StoreGatewayPort storeClient;
  private final ApplicationEventPublisherPort applicationEventPublisher;
  private final PaymentTransactionPersistencePort paymentTransactionRepository;
  private final WalletTransactionPersistencePort walletTransactionRepository;
  private final TransactionPort transactionPort;
  private final OfferEvaluationService offerEvaluationService;
  private LoyaltyHoldPort loyaltyHoldClient;
  private final OrderStorePickupPersistencePort orderStorePickupRepository;
  private final AppliedOfferCodecPort appliedOfferCodec;
  private ReceiptGatewayPort receiptGatewayPort;

  public OrderProcessingService(
      OrderPersistencePort orderRepository,
      StoreGatewayPort storeClient,
      ApplicationEventPublisherPort applicationEventPublisher,
      PaymentTransactionPersistencePort paymentTransactionRepository,
      WalletTransactionPersistencePort walletTransactionRepository) {
    this(
        orderRepository,
        storeClient,
        applicationEventPublisher,
        paymentTransactionRepository,
        walletTransactionRepository,
        null,
        null,
        null,
        null,
        null);
  }

  @SuppressWarnings("PMD.ExcessiveParameterList")
  public OrderProcessingService(
      OrderPersistencePort orderRepository,
      StoreGatewayPort storeClient,
      ApplicationEventPublisherPort applicationEventPublisher,
      PaymentTransactionPersistencePort paymentTransactionRepository,
      WalletTransactionPersistencePort walletTransactionRepository,
      TransactionPort transactionPort,
      OfferEvaluationService offerEvaluationService,
      LoyaltyHoldPort loyaltyHoldClient,
      OrderStorePickupPersistencePort orderStorePickupRepository,
      AppliedOfferCodecPort appliedOfferCodec) {
    this.orderRepository = orderRepository;
    this.storeClient = storeClient;
    this.applicationEventPublisher = applicationEventPublisher;
    this.paymentTransactionRepository = paymentTransactionRepository;
    this.walletTransactionRepository = walletTransactionRepository;
    this.transactionPort = transactionPort;
    this.offerEvaluationService = offerEvaluationService;
    this.loyaltyHoldClient = loyaltyHoldClient;
    this.orderStorePickupRepository = orderStorePickupRepository;
    this.appliedOfferCodec = appliedOfferCodec;
  }

  public void setReceiptGatewayPort(ReceiptGatewayPort receiptGatewayPort) {
    this.receiptGatewayPort = receiptGatewayPort;
  }

  @Override
  public OfferEvaluation previewOrder(CreateOrderCommand request, String customerId) {
    return previewOrder(request, customerId, null);
  }

  @Override
  public OfferEvaluation previewOrder(
      CreateOrderCommand request, String customerId, String callerBearerToken) {
    if (request == null || request.items() == null || request.items().isEmpty()) {
      return new OfferEvaluation(
          BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
    }
    List<OrderItemCommand> productItems =
        request.items().stream()
            .filter(i -> i.resolvedItemType() == OrderItemType.PRODUCT)
            .toList();
    if (productItems.isEmpty()) {
      return new OfferEvaluation(
          BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
    }
    if (offerEvaluationService == null) {
      BigDecimal total =
          productItems.stream()
              .map(i -> i.unitPrice().multiply(BigDecimal.valueOf(i.quantity())))
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      return new OfferEvaluation(total, BigDecimal.ZERO, total, false, List.of(), List.of());
    }
    return (callerBearerToken != null && !callerBearerToken.isBlank())
        ? offerEvaluationService.evaluate(
            toOfferInputs(productItems), customerId, callerBearerToken)
        : offerEvaluationService.evaluate(toOfferInputs(productItems), customerId);
  }

  private OfferEvaluation evaluateOrderOffers(
      List<OrderItemCommand> productItems, String customerId, String callerBearerToken) {
    if (offerEvaluationService == null || productItems.isEmpty()) {
      return null;
    }
    return (callerBearerToken != null && !callerBearerToken.isBlank())
        ? offerEvaluationService.evaluate(
            toOfferInputs(productItems), customerId, callerBearerToken)
        : offerEvaluationService.evaluate(toOfferInputs(productItems), customerId);
  }

  @Override
  public OrderDetails createOrder(
      CreateOrderCommand request, String customerId, String customerEmail) {
    return createOrder(request, new CustomerContext(customerId, customerEmail, null, null));
  }

  @Override
  public OrderDetails createOrder(
      CreateOrderCommand request,
      String customerId,
      String customerEmail,
      String authenticatedClientCode) {
    return createOrder(
        request, new CustomerContext(customerId, customerEmail, authenticatedClientCode, null));
  }

  @Override
  public OrderDetails createOrder(CreateOrderCommand request, CustomerContext customer) {
    String customerId = customer != null ? customer.customerId() : null;
    String customerEmail = customer != null ? customer.customerEmail() : null;
    String authenticatedClientCode = customer != null ? customer.clientCode() : null;
    String callerBearerToken = customer != null ? customer.bearerToken() : null;
    if (request.items() == null || request.items().isEmpty()) {
      throw new IllegalArgumentException("Order must contain at least one item");
    }

    validateItemPrices(request.items());

    List<OrderItemCommand> productItems =
        request.items().stream()
            .filter(i -> i.resolvedItemType() == OrderItemType.PRODUCT)
            .toList();
    List<OrderItemCommand> giftItems =
        request.items().stream().filter(i -> i.resolvedItemType() == OrderItemType.GIFT).toList();
    if (!giftItems.isEmpty()) {
      validateGiftsHaveStoreProduct(productItems, giftItems);
      if (loyaltyHoldClient == null) {
        throw new IllegalStateException(
            "Loyalty service client is not configured to reserve gift items");
      }
    }

    OfferEvaluation offerEvaluation =
        evaluateOrderOffers(productItems, customerId, callerBearerToken);
    List<ReservedItem> reservedItems = reserveStock(productItems);
    List<FreeProductGrant> confirmedFreeProducts = new ArrayList<>();
    List<AppliedOffer> confirmedAppliedOffers =
        offerEvaluation != null ? new ArrayList<>(offerEvaluation.appliedOffers()) : List.of();
    if (offerEvaluation != null && !offerEvaluation.freeProducts().isEmpty()) {
      for (FreeProductGrant grant : offerEvaluation.freeProducts()) {
        try {
          storeClient.updateStock(grant.storeUid(), grant.productUid(), -grant.quantity());
          reservedItems.add(
              new ReservedItem(grant.storeUid(), grant.productUid(), grant.quantity()));
          confirmedFreeProducts.add(grant);
        } catch (RuntimeException ex) {
          if (log.isWarnEnabled()) {
            log.warn(
                "Could not reserve free product {} for store {}: {}",
                grant.productUid(),
                grant.storeUid(),
                ex.getMessage());
          }
          confirmedAppliedOffers.removeIf(
              o ->
                  grant.productUid().equals(o.freeProductUid())
                      && grant.storeUid().equals(o.storeUid()));
        }
      }
    }

    Order order =
        buildOrderEntity(
            request,
            customerId,
            customerEmail,
            authenticatedClientCode,
            offerEvaluation,
            confirmedFreeProducts,
            confirmedAppliedOffers);

    boolean holdCreated = false;
    try {
      if (!giftItems.isEmpty()) {
        holdCreated = reserveGiftHold(order, giftItems, customerId);
      }
      return transactionPort != null
          ? transactionPort.executeInTransaction(() -> persistAndMapOrder(order))
          : persistAndMapOrder(order);
    } catch (RuntimeException ex) {
      rollbackReservedStock(reservedItems);
      if (holdCreated && loyaltyHoldClient != null) {
        loyaltyHoldClient.releaseHold(order.getOrderReference());
      }
      throw ex;
    }
  }

  private static List<OfferItemInput> toOfferInputs(List<OrderItemCommand> productItems) {
    return productItems.stream()
        .map(
            i ->
                new OfferItemInput(
                    i.storeUid(), i.storeName(), i.productUid(), i.unitPrice(), i.quantity()))
        .toList();
  }

  private boolean reserveGiftHold(
      Order order, List<OrderItemCommand> giftItems, String customerId) {
    if (customerId == null || customerId.isBlank()) {
      throw new ForbiddenException("Authentification requise pour commander un cadeau fidélité.");
    }
    List<HoldItem> holdItems =
        giftItems.stream()
            .map(i -> new HoldItem(i.storeUid(), i.productUid(), i.quantity()))
            .toList();
    LoyaltyHoldResult hold =
        loyaltyHoldClient.createHold(
            new LoyaltyHoldCommand(
                order.getOrderReference(), customerId, order.getExpiresAt(), holdItems));
    if (hold == null || hold.items() == null) {
      if (hold != null) {
        loyaltyHoldClient.releaseHold(order.getOrderReference());
      }
      throw new IllegalStateException(
          "Loyalty service returned an empty hold response for gift reservation");
    }
    Map<UUID, Integer> unitCostByGift = new LinkedHashMap<>();
    for (ReservedGiftItem hItem : hold.items()) {
      if (hItem.giftUid() != null) {
        unitCostByGift.put(hItem.giftUid(), hItem.unitPointsCost());
      }
    }
    int totalPoints = 0;
    for (OrderItem item : order.getItems()) {
      if (item.getItemType() == OrderItemType.GIFT) {
        Integer unitPts = unitCostByGift.get(item.getProductUid());
        if (unitPts == null || unitPts <= 0) {
          loyaltyHoldClient.releaseHold(order.getOrderReference());
          throw new IllegalStateException(
              "Invalid or missing points cost in loyalty hold for gift " + item.getProductUid());
        }
        int linePts = unitPts * item.getQuantity();
        item.setPointsCost(linePts);
        totalPoints += linePts;
      }
    }
    order.setTotalPointsCost(totalPoints);
    return true;
  }

  @Override
  public boolean hasCustomerPurchasedInStore(String userId, UUID storeUid) {
    if (userId == null || userId.isBlank() || storeUid == null) {
      return false;
    }
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> orderRepository.existsSettledOrderForCustomerAndStore(trimmed, storeUid))
        : orderRepository.existsSettledOrderForCustomerAndStore(trimmed, storeUid);
  }

  @Override
  public List<UUID> getCustomerPurchasedStoreUids(String userId) {
    if (userId == null || userId.isBlank()) {
      return List.of();
    }
    String trimmed = userId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> orderRepository.findSettledStoreUidsByCustomerId(trimmed))
        : orderRepository.findSettledStoreUidsByCustomerId(trimmed);
  }

  private Order buildOrderEntity(
      CreateOrderCommand request,
      String customerId,
      String customerEmail,
      String authenticatedClientCode,
      OfferEvaluation offerEvaluation,
      List<FreeProductGrant> confirmedFreeProducts,
      List<AppliedOffer> confirmedAppliedOffers) {
    String effectiveEmail =
        (customerEmail != null && !customerEmail.isBlank())
            ? customerEmail
            : request.customerEmail();
    String effectiveClientCode =
        (authenticatedClientCode != null && !authenticatedClientCode.isBlank())
            ? authenticatedClientCode.trim()
            : null;

    Instant now = Instant.now();
    Instant expiresAt = now.plus(DEFAULT_LOCK_DURATION);
    Order order =
        Order.builder()
            .uid(UUID.randomUUID())
            .orderReference(generateOrderReference())
            .customerId(customerId)
            .customerEmail(effectiveEmail)
            .clientCode(effectiveClientCode)
            .currency("EUR")
            .status(OrderStatus.PENDING_PAYMENT)
            .expiresAt(expiresAt)
            .createdAt(now)
            .updatedAt(now)
            .items(new ArrayList<>())
            .build();

    BigDecimal totalOrderAmount = BigDecimal.ZERO;
    for (OrderItemCommand itemReq : request.items()) {
      BigDecimal lineTotal = itemReq.unitPrice().multiply(BigDecimal.valueOf(itemReq.quantity()));
      totalOrderAmount = totalOrderAmount.add(lineTotal);
      order.addItem(
          OrderItem.builder()
              .uid(UUID.randomUUID())
              .order(order)
              .storeUid(itemReq.storeUid())
              .storeName(itemReq.storeName())
              .productUid(itemReq.productUid())
              .productName(itemReq.productName())
              .unitPrice(itemReq.unitPrice())
              .quantity(itemReq.quantity())
              .totalPrice(lineTotal)
              .itemType(itemReq.resolvedItemType())
              .pointsCost(0)
              .build());
    }
    for (FreeProductGrant freeGrant : confirmedFreeProducts) {
      order.addItem(
          OrderItem.builder()
              .uid(UUID.randomUUID())
              .order(order)
              .storeUid(freeGrant.storeUid())
              .storeName(freeGrant.storeName())
              .productUid(freeGrant.productUid())
              .productName(freeGrant.productName() + " (Offert)")
              .unitPrice(BigDecimal.ZERO)
              .quantity(freeGrant.quantity())
              .totalPrice(BigDecimal.ZERO)
              .itemType(OrderItemType.PRODUCT)
              .pointsCost(0)
              .build());
    }

    BigDecimal discountAmount =
        offerEvaluation != null && offerEvaluation.totalDiscount() != null
            ? offerEvaluation.totalDiscount()
            : BigDecimal.ZERO;
    order.setDiscountAmount(discountAmount);
    order.setTotalAmount(totalOrderAmount.subtract(discountAmount).max(BigDecimal.ZERO));
    order.setAppliedOffersJson(serializeAppliedOffers(confirmedAppliedOffers));
    order.setTotalPointsCost(0);
    return order;
  }

  private OrderDetails persistAndMapOrder(Order order) {
    Order saved = orderRepository.save(order);
    if (log.isInfoEnabled()) {
      log.info(
          "Order created successfully: reference={}, totalAmount={} EUR, itemsCount={}, status={}",
          saved.getOrderReference(),
          saved.getTotalAmount(),
          saved.getItems().size(),
          saved.getStatus());
    }
    return mapToResponse(saved);
  }

  @Override
  public List<OrderDetails> getOrders(String callerUserId, String callerRole) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> doGetOrders(callerUserId, callerRole))
        : doGetOrders(callerUserId, callerRole);
  }

  private List<OrderDetails> doGetOrders(String callerUserId, String callerRole) {
    List<Order> orders;
    if (ROLE_ADMIN.equalsIgnoreCase(callerRole)) {
      orders = orderRepository.findAll();
    } else if (callerUserId != null && !callerUserId.isBlank()) {
      orders = orderRepository.findByCustomerIdOrderByCreatedAtDesc(callerUserId);
    } else {
      orders = List.of();
    }
    Map<Long, Map<UUID, OrderStorePickup>> pickupsByOrder = loadPickupsForOrders(orders);
    return orders.stream()
        .map(
            o ->
                mapToResponse(
                    o,
                    o.getId() != null
                        ? pickupsByOrder.getOrDefault(o.getId(), Map.of())
                        : Map.of()))
        .toList();
  }

  @Override
  public DomainPage<OrderDetails> getOrders(
      String callerUserId, String callerRole, DomainPageRequest pageRequest) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> doGetOrdersPage(callerUserId, callerRole, pageRequest))
        : doGetOrdersPage(callerUserId, callerRole, pageRequest);
  }

  private DomainPage<OrderDetails> doGetOrdersPage(
      String callerUserId, String callerRole, DomainPageRequest pageRequest) {
    DomainPage<Order> orders;
    if (ROLE_ADMIN.equalsIgnoreCase(callerRole)) {
      orders = orderRepository.findAll(pageRequest);
    } else if (callerUserId != null && !callerUserId.isBlank()) {
      orders = orderRepository.findByCustomerIdOrderByCreatedAtDesc(callerUserId, pageRequest);
    } else {
      orders = new DomainPage<>(List.of(), pageRequest.page(), pageRequest.size(), 0, 0);
    }
    Map<Long, Map<UUID, OrderStorePickup>> pickupsByOrder = loadPickupsForOrders(orders.content());
    List<OrderDetails> mapped =
        orders.content().stream()
            .map(
                o ->
                    mapToResponse(
                        o,
                        o.getId() != null
                            ? pickupsByOrder.getOrDefault(o.getId(), Map.of())
                            : Map.of()))
            .toList();
    return new DomainPage<>(
        mapped,
        orders.pageNumber(),
        orders.pageSize(),
        orders.totalElements(),
        orders.totalPages());
  }

  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops")
  private Map<Long, Map<UUID, OrderStorePickup>> loadPickupsForOrders(List<Order> orders) {
    if (orderStorePickupRepository == null || orders == null || orders.isEmpty()) {
      return Map.of();
    }
    List<Long> orderIds = orders.stream().map(Order::getId).filter(Objects::nonNull).toList();
    if (orderIds.isEmpty()) {
      return Map.of();
    }
    Map<Long, Map<UUID, OrderStorePickup>> result = new LinkedHashMap<>();
    for (OrderStorePickup p : orderStorePickupRepository.findByOrderIdIn(orderIds)) {
      if (p.getOrder() != null && p.getOrder().getId() != null && p.getStoreUid() != null) {
        result
            .computeIfAbsent(p.getOrder().getId(), k -> new LinkedHashMap<>())
            .put(p.getStoreUid(), p);
      }
    }
    return result;
  }

  @Override
  public Optional<Order> resolveDomainOrder(String identifier) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> resolveOrder(identifier))
        : resolveOrder(identifier);
  }

  public Optional<Order> resolveOrder(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      return Optional.empty();
    }
    String trimmed = identifier.trim();
    try {
      UUID uid = UUID.fromString(trimmed);
      Optional<Order> byUid = orderRepository.findByUid(uid);
      if (byUid.isPresent()) {
        return byUid;
      }
    } catch (IllegalArgumentException ignored) {
      // Not a UUID, lookup by order reference
    }
    Optional<Order> byRef = orderRepository.findByOrderReference(trimmed);
    if (byRef.isPresent()) {
      return byRef;
    }
    return Optional.empty();
  }

  @Override
  public void verifyOrderPaymentSettled(String orderReference) {
    if (transactionPort != null) {
      transactionPort.executeReadOnly(
          () -> {
            doVerifyOrderPaymentSettled(orderReference);
            return null;
          });
    } else {
      doVerifyOrderPaymentSettled(orderReference);
    }
  }

  private void doVerifyOrderPaymentSettled(String orderReference) {
    Order order =
        resolveOrder(orderReference)
            .orElseThrow(
                () ->
                    new OrderNotFoundException(
                        "Order with identifier " + orderReference + " not found"));

    List<String> orderIdentifiers = new ArrayList<>();
    if (order.getOrderReference() != null && !order.getOrderReference().isBlank()) {
      orderIdentifiers.add(order.getOrderReference());
    }
    if (order.getUid() != null) {
      orderIdentifiers.add(order.getUid().toString());
    }

    BigDecimal approvedCardAmount =
        orderIdentifiers.isEmpty()
            ? BigDecimal.ZERO
            : Objects.requireNonNullElse(
                paymentTransactionRepository.sumApprovedAmountByReferences(orderIdentifiers),
                BigDecimal.ZERO);
    BigDecimal walletDebitedAmount =
        Objects.requireNonNullElse(
            walletTransactionRepository.sumAmountByOrderReferenceAndType(
                order.getOrderReference(), WalletTransactionType.DEBIT),
            BigDecimal.ZERO);
    BigDecimal totalSettled = approvedCardAmount.add(walletDebitedAmount);

    if (order.getTotalAmount() == null || totalSettled.compareTo(order.getTotalAmount()) < 0) {
      throw new ForbiddenException(
          "Payment proof required: settled amount does not cover the order total");
    }
  }

  @Override
  public void verifyMerchantOwnsOrderStore(OrderDetails order, String rawBearerToken) {
    Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(rawBearerToken);
    if (merchantStoreUids.isEmpty()) {
      throw new ForbiddenException(
          "Access denied: unable to verify merchant store ownership for this order");
    }
    boolean ownsAnyStore =
        order.storeSummaries() != null
            && order.storeSummaries().stream()
                .anyMatch(s -> s.storeUid() != null && merchantStoreUids.contains(s.storeUid()));
    if (!ownsAnyStore && order.items() != null) {
      ownsAnyStore =
          order.items().stream()
              .anyMatch(i -> i.storeUid() != null && merchantStoreUids.contains(i.storeUid()));
    }
    if (!ownsAnyStore) {
      throw new ForbiddenException(
          "Access denied: merchants can only access orders containing their own stores");
    }
  }

  @Override
  public OrderDetails getOrderByReference(String identifier) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> doGetOrderByReference(identifier))
        : doGetOrderByReference(identifier);
  }

  private OrderDetails doGetOrderByReference(String identifier) {
    Order order =
        resolveOrder(identifier)
            .orElseThrow(
                () ->
                    new OrderNotFoundException(
                        "Order with identifier " + identifier + " not found"));
    return mapToResponse(order);
  }

  /**
   * Resolves an order by reference, UID, or ID and maps it to {@link OrderDetails} within a
   * read-only transaction so lazy associations (such as {@code items}) are initialized safely.
   */
  @Override
  public Optional<OrderDetails> findOrderDetails(String identifier) {
    return transactionPort != null
        ? transactionPort.executeReadOnly(() -> resolveOrder(identifier).map(this::mapToResponse))
        : resolveOrder(identifier).map(this::mapToResponse);
  }

  /** Marks the receipt email as sent for the given order reference inside a transaction. */
  @Override
  public void markReceiptSent(String orderReference) {
    if (transactionPort != null) {
      transactionPort.executeInTransaction(
          () -> {
            doMarkReceiptSent(orderReference);
            return null;
          });
    } else {
      doMarkReceiptSent(orderReference);
    }
  }

  private void doMarkReceiptSent(String orderReference) {
    resolveOrder(orderReference)
        .ifPresent(
            order -> {
              order.setReceiptSentAt(Instant.now());
              orderRepository.save(order);
            });
  }

  @Override
  public OrderDetails updateOrderStatus(String identifier, String newStatus) {
    return transactionPort != null
        ? transactionPort.executeInTransaction(() -> doUpdateOrderStatus(identifier, newStatus))
        : doUpdateOrderStatus(identifier, newStatus);
  }

  private OrderDetails doUpdateOrderStatus(String identifier, String newStatus) {
    Order order =
        resolveOrder(identifier)
            .orElseThrow(
                () ->
                    new OrderNotFoundException(
                        "Order with identifier " + identifier + " not found"));

    OrderStatus status;
    try {
      status = OrderStatus.valueOf(newStatus.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException("Invalid order status: " + newStatus, ex);
    }

    if (order.getStatus() == status) {
      if (log.isInfoEnabled()) {
        log.info(
            "Order {} is already in status {}, skipping status update and event publication",
            identifier,
            status);
      }
      return mapToResponse(order);
    }

    if (order.isTerminal()) {
      throw new IllegalStateException(
          "Cannot change status of an order that is already " + order.getStatus());
    }

    releaseStockIfCancelledOrExpired(order, status);

    order.transitionTo(status, Instant.now());
    Order updated = orderRepository.save(order);

    if (status == OrderStatus.PAID) {
      OrderPaidMessage kafkaMessage = buildOrderPaidMessage(updated);
      applicationEventPublisher.publishOrderPaid(updated.getOrderReference(), kafkaMessage);
    }

    if (log.isInfoEnabled()) {
      log.info("Order status updated: identifier={}, newStatus={}", identifier, status);
    }
    return mapToResponse(updated);
  }

  /**
   * Periodically expires PENDING_PAYMENT orders whose lock window has elapsed and releases their
   * reserved stock in Store Service.
   */
  @Override
  public void expirePendingOrders() {
    if (transactionPort != null) {
      transactionPort.executeInTransaction(
          () -> {
            doExpirePendingOrders();
            return null;
          });
    } else {
      doExpirePendingOrders();
    }
  }

  private void doExpirePendingOrders() {
    Instant now = Instant.now();
    List<Order> expiredOrders =
        orderRepository.findByStatusAndExpiresAtBefore(OrderStatus.PENDING_PAYMENT, now);
    if (expiredOrders.isEmpty()) {
      return;
    }

    for (Order order : expiredOrders) {
      releaseStockIfCancelledOrExpired(order, OrderStatus.EXPIRED);
      order.transitionTo(OrderStatus.EXPIRED, now);
    }
    orderRepository.saveAll(expiredOrders);
    if (log.isInfoEnabled()) {
      log.info("Expired {} stale PENDING_PAYMENT order(s).", expiredOrders.size());
    }
  }

  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops")
  public OrderDetails mapToResponse(Order order) {
    Map<UUID, OrderStorePickup> storePickups = new LinkedHashMap<>();
    if (orderStorePickupRepository != null && order.getId() != null) {
      for (OrderStorePickup p : orderStorePickupRepository.findByOrderId(order.getId())) {
        if (p.getStoreUid() != null) {
          storePickups.put(p.getStoreUid(), p);
        }
      }
    }
    return mapToResponse(order, storePickups);
  }

  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops")
  private OrderDetails mapToResponse(
      Order order, Map<UUID, OrderStorePickup> storePickupsByStoreUid) {
    List<OrderItemDetails> itemResponses = new ArrayList<>();
    Map<UUID, List<OrderItemDetails>> storeItemsMap = new LinkedHashMap<>();
    Map<UUID, String> storeNamesMap = new LinkedHashMap<>();

    for (OrderItem item : order.getItems()) {
      OrderItemDetails itemResp =
          new OrderItemDetails(
              item.getUid(),
              item.getStoreUid(),
              item.getStoreName(),
              item.getProductUid(),
              item.getProductName(),
              item.getUnitPrice(),
              item.getQuantity(),
              item.getTotalPrice(),
              item.getItemType() != null ? item.getItemType() : OrderItemType.PRODUCT,
              item.getPointsCost() != null ? item.getPointsCost() : 0);
      itemResponses.add(itemResp);

      storeItemsMap.computeIfAbsent(item.getStoreUid(), k -> new ArrayList<>()).add(itemResp);
      if (item.getStoreName() != null && !item.getStoreName().isBlank()) {
        storeNamesMap.put(item.getStoreUid(), item.getStoreName());
      }
    }

    List<OrderStoreSummary> storeSummaries = new ArrayList<>();
    for (Map.Entry<UUID, List<OrderItemDetails>> entry : storeItemsMap.entrySet()) {
      UUID storeUid = entry.getKey();
      List<OrderItemDetails> storeItems = entry.getValue();

      BigDecimal subtotal =
          storeItems.stream()
              .map(OrderItemDetails::totalPrice)
              .reduce(BigDecimal.ZERO, BigDecimal::add);

      int count = storeItems.stream().mapToInt(OrderItemDetails::quantity).sum();

      String storeName = storeNamesMap.getOrDefault(storeUid, "Commerce " + storeUid);
      OrderStorePickup pickup =
          (storePickupsByStoreUid != null && storeUid != null)
              ? storePickupsByStoreUid.get(storeUid)
              : null;
      String pickupStatus = MerchantStoreOrderMapper.resolveEffectivePickupStatus(order, pickup);
      Instant pickedUpAt =
          pickup != null
              ? pickup.getPickedUpAt()
              : (order.getStatus() == OrderStatus.COMPLETED ? order.getUpdatedAt() : null);

      storeSummaries.add(
          new OrderStoreSummary(
              storeUid,
              storeName,
              subtotal,
              count,
              storeItems,
              pickupStatus,
              pickup != null ? pickup.getPickupDeadline() : null,
              pickup != null ? pickup.getPickupCode() : null,
              pickup != null ? pickup.getValidatedAt() : null,
              pickedUpAt));
    }

    return new OrderDetails(
        order.getUid(),
        order.getOrderReference(),
        order.getCustomerId(),
        order.getCustomerEmail(),
        order.getClientCode(),
        order.getTotalAmount(),
        order.getCurrency(),
        order.getStatus().name(),
        order.getExpiresAt(),
        order.getCreatedAt(),
        storeSummaries,
        itemResponses,
        order.getReceiptSentAt(),
        order.getUpdatedAt(),
        order.getTotalPointsCost() != null ? order.getTotalPointsCost() : 0,
        order.getDiscountAmount() != null ? order.getDiscountAmount() : BigDecimal.ZERO,
        deserializeAppliedOffers(order.getAppliedOffersJson()));
  }

  private String serializeAppliedOffers(List<AppliedOffer> offers) {
    if (appliedOfferCodec == null || offers == null || offers.isEmpty()) {
      return null;
    }
    return appliedOfferCodec.serialize(offers);
  }

  private List<AppliedOffer> deserializeAppliedOffers(String json) {
    if (appliedOfferCodec == null || json == null || json.isBlank()) {
      return List.of();
    }
    return appliedOfferCodec.deserialize(json);
  }

  private List<ReservedItem> reserveStock(List<OrderItemCommand> items) {
    List<ReservedItem> reservedItems = new ArrayList<>();
    try {
      for (OrderItemCommand itemReq : items) {
        storeClient.updateStock(itemReq.storeUid(), itemReq.productUid(), -itemReq.quantity());
        reservedItems.add(
            new ReservedItem(itemReq.storeUid(), itemReq.productUid(), itemReq.quantity()));
      }
      return reservedItems;
    } catch (RuntimeException ex) {
      rollbackReservedStock(reservedItems);
      throw ex;
    }
  }

  private void rollbackReservedStock(List<ReservedItem> reservedItems) {
    if (log.isWarnEnabled()) {
      log.warn("Stock reservation failed. Rolling back {} items.", reservedItems.size());
    }
    for (ReservedItem reserved : reservedItems) {
      try {
        storeClient.updateStock(reserved.storeUid(), reserved.productUid(), reserved.quantity());
      } catch (RuntimeException rollbackEx) {
        if (log.isErrorEnabled()) {
          log.error(
              "Rollback failed for store {} product {}: {}",
              reserved.storeUid(),
              reserved.productUid(),
              rollbackEx.getMessage());
        }
      }
    }
  }

  private void releaseStockIfCancelledOrExpired(Order order, OrderStatus newStatus) {
    if (!order.shouldReleaseStockOnTransition(newStatus)) {
      return;
    }

    if (log.isInfoEnabled()) {
      log.info(
          "Order {} transitioning from {} to {}; releasing reserved stock.",
          order.getOrderReference(),
          order.getStatus(),
          newStatus);
    }
    boolean hasGifts = false;
    for (OrderItem item : order.getItems()) {
      if (item.getItemType() == OrderItemType.GIFT) {
        hasGifts = true;
        continue;
      }
      try {
        storeClient.updateStock(item.getStoreUid(), item.getProductUid(), item.getQuantity());
      } catch (RuntimeException ex) {
        if (log.isErrorEnabled()) {
          log.error(
              "Failed to release stock for order {} store {} product {}: {}",
              order.getOrderReference(),
              item.getStoreUid(),
              item.getProductUid(),
              ex.getMessage());
        }
      }
    }
    if (hasGifts && loyaltyHoldClient != null) {
      loyaltyHoldClient.releaseHold(order.getOrderReference());
    }
  }

  @SuppressWarnings("PMD.PreserveStackTrace")
  private void validateItemPrices(List<OrderItemCommand> items) {
    if (items.size() <= SINGLE_ITEM_COUNT) {
      validateSingleItemPrice(items.get(0));
      return;
    }
    List<CompletableFuture<Void>> futures =
        items.stream()
            .map(item -> CompletableFuture.runAsync(() -> validateSingleItemPrice(item)))
            .toList();
    try {
      CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
    } catch (CompletionException ex) {
      if (ex.getCause() instanceof RuntimeException runtimeEx) {
        throw runtimeEx;
      }
      throw ex;
    }
  }

  private void validateGiftsHaveStoreProduct(
      List<OrderItemCommand> productItems, List<OrderItemCommand> giftItems) {
    Set<UUID> productStores = new java.util.HashSet<>();
    for (OrderItemCommand product : productItems) {
      productStores.add(product.storeUid());
    }
    for (OrderItemCommand gift : giftItems) {
      if (!productStores.contains(gift.storeUid())) {
        throw new IllegalArgumentException(
            "Gift item "
                + gift.productUid()
                + " requires at least one Click & Collect product from store "
                + gift.storeUid());
      }
    }
  }

  private void validateSingleItemPrice(OrderItemCommand item) {
    if (item.resolvedItemType() == OrderItemType.GIFT) {
      if (item.unitPrice() == null || item.unitPrice().compareTo(BigDecimal.ZERO) != 0) {
        throw new IllegalArgumentException(
            "Gift item unit price must be 0.00 EUR (RG002) for gift " + item.productUid());
      }
      return;
    }
    if (item.unitPrice() == null || item.unitPrice().compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException(
          "Unit price must be strictly positive for product " + item.productUid());
    }
    Optional<BigDecimal> verifiedPrice =
        storeClient.getProductPrice(item.storeUid(), item.productUid());
    if (verifiedPrice.isEmpty()) {
      throw new StoreServiceUnavailableException(
          "Unable to verify price for product "
              + item.productUid()
              + " in store "
              + item.storeUid());
    }
    if (verifiedPrice.get().compareTo(item.unitPrice()) != 0) {
      throw new IllegalArgumentException(
          "Price mismatch for product "
              + item.productUid()
              + ": expected "
              + verifiedPrice.get()
              + " EUR but received "
              + item.unitPrice()
              + " EUR");
    }
  }

  private String generateOrderReference() {
    String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
    String randomSuffix =
        UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    return "CMD-CC-" + datePart + "-" + randomSuffix;
  }

  private OrderPaidMessage buildOrderPaidMessage(Order order) {
    List<StoreBreakdown> breakdowns = computeStoreBreakdowns(order.getItems());
    List<GiftItemBreakdown> gifts = extractGiftBreakdowns(order.getItems());
    int totalPoints = order.getTotalPointsCost() != null ? order.getTotalPointsCost() : 0;
    return new OrderPaidMessage(
        order.getOrderReference(),
        order.getCustomerId(),
        order.getClientCode(),
        order.getTotalAmount(),
        order.getCurrency(),
        breakdowns,
        Instant.now(),
        totalPoints,
        gifts);
  }

  private List<GiftItemBreakdown> extractGiftBreakdowns(List<OrderItem> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }
    return items.stream()
        .filter(item -> item.getItemType() == OrderItemType.GIFT)
        .map(
            item ->
                new GiftItemBreakdown(
                    item.getStoreUid(),
                    item.getProductUid(),
                    item.getProductName(),
                    item.getQuantity() != null ? item.getQuantity() : 0,
                    item.getPointsCost() != null ? item.getPointsCost() : 0))
        .toList();
  }

  private List<StoreBreakdown> computeStoreBreakdowns(List<OrderItem> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }
    Map<UUID, BigDecimal> storeAmounts = new LinkedHashMap<>();
    Map<UUID, String> storeNames = new LinkedHashMap<>();
    for (OrderItem item : items) {
      UUID storeUid = item.getStoreUid();
      if (storeUid == null) {
        continue;
      }
      BigDecimal itemTotal = Objects.requireNonNullElse(item.getTotalPrice(), BigDecimal.ZERO);
      storeAmounts.merge(storeUid, itemTotal, BigDecimal::add);
      if (item.getStoreName() != null) {
        storeNames.putIfAbsent(storeUid, item.getStoreName());
      }
    }
    List<StoreBreakdown> breakdowns = new ArrayList<>();
    storeAmounts.forEach(
        (storeUid, amount) -> {
          if (amount.compareTo(BigDecimal.ZERO) > 0) {
            breakdowns.add(new StoreBreakdown(storeUid, storeNames.get(storeUid), amount));
          }
        });
    return breakdowns;
  }

  @Override
  public OrderDetails getOrderByReferenceForCaller(String identifier, CallerContext caller) {
    OrderDetails order = getOrderByReference(identifier);
    verifyOrderReadAccess(order, caller);
    return order;
  }

  @Override
  public OrderItinerary getOrderItinerary(
      String reference, ItineraryCommand command, CallerContext caller) {
    OrderDetails order = getOrderByReferenceForCaller(reference, caller);
    if (order.storeSummaries() == null || order.storeSummaries().isEmpty()) {
      throw new IllegalArgumentException("Aucun commerce associé à cette commande.");
    }
    List<UUID> storeUids =
        order.storeSummaries().stream()
            .map(OrderStoreSummary::storeUid)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    if (storeUids.isEmpty()) {
      throw new IllegalArgumentException(
          "Aucun identifiant de commerce valide (storeUid) n'est associé à cette commande.");
    }
    String mode =
        (command != null && command.transportMode() != null) ? command.transportMode() : "DRIVING";
    ItineraryRequest req =
        new ItineraryRequest(
            storeUids,
            command != null ? command.originLatitude() : null,
            command != null ? command.originLongitude() : null,
            command != null ? command.originAddress() : null,
            mode,
            command != null ? command.departureTime() : null);
    return storeClient.optimizeItinerary(req);
  }

  @Override
  public OrderDetails updateOrderStatus(String reference, String newStatus, CallerContext caller) {
    OrderDetails existingOrder = getOrderByReferenceForCaller(reference, caller);
    String callerRole = caller != null ? caller.role() : null;
    String callerUserId = caller != null ? caller.userId() : null;
    String rawToken = caller != null ? caller.rawBearerToken() : null;

    if (!ROLE_ADMIN.equalsIgnoreCase(callerRole)) {
      boolean isPaidTransition = OrderStatus.PAID.name().equalsIgnoreCase(newStatus);
      boolean isCancelTransition = OrderStatus.CANCELLED.name().equalsIgnoreCase(newStatus);
      if (ROLE_CLIENT.equalsIgnoreCase(callerRole)) {
        enforceClientStatusRules(existingOrder, isPaidTransition, isCancelTransition);
      } else if (ROLE_MERCHANT.equalsIgnoreCase(callerRole)) {
        enforceMerchantStatusRules(
            existingOrder, newStatus, callerUserId, rawToken, isPaidTransition, isCancelTransition);
      }
      if (isPaidTransition
          && (ROLE_CLIENT.equalsIgnoreCase(callerRole)
              || ROLE_MERCHANT.equalsIgnoreCase(callerRole))) {
        verifyOrderPaymentSettled(reference);
      }
    }

    return updateOrderStatus(reference, newStatus);
  }

  private void enforceClientStatusRules(
      OrderDetails existingOrder, boolean isPaidTransition, boolean isCancelTransition) {
    if (!isPaidTransition && !isCancelTransition) {
      throw new ForbiddenException(
          "Access denied: clients are only permitted to pay or cancel their own pending orders");
    }
    if (existingOrder == null
        || !OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(existingOrder.status())) {
      throw new ForbiddenException(
          "Access denied: clients can only cancel orders in PENDING_PAYMENT status");
    }
  }

  private void enforceMerchantStatusRules(
      OrderDetails existingOrder,
      String targetStatus,
      String userId,
      String rawToken,
      boolean isPaidTransition,
      boolean isCancelTransition) {
    boolean isOwner =
        existingOrder != null && userId != null && userId.equals(existingOrder.customerId());
    if (isOwner) {
      boolean isPendingOrder =
          OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(existingOrder.status());
      boolean isAllowedCustomerTransition =
          isPendingOrder && (isPaidTransition || isCancelTransition);
      if (!isAllowedCustomerTransition) {
        verifyMerchantOwnsOrderStore(existingOrder, rawToken);
      }
    }
    boolean isCompletedTransition = OrderStatus.COMPLETED.name().equalsIgnoreCase(targetStatus);
    if (isCompletedTransition
        && existingOrder != null
        && !OrderStatus.PAID.name().equalsIgnoreCase(existingOrder.status())) {
      throw new ForbiddenException(
          "Access denied: only PAID orders can be transitioned to COMPLETED");
    }
  }

  @Override
  public ReceiptDocument downloadOrderReceipt(String identifier, CallerContext caller) {
    OrderDetails order = getOrderByReference(identifier);
    verifyReceiptDownloadAccess(order, caller);
    if (receiptGatewayPort == null) {
      throw new IllegalStateException("Receipt service is not configured");
    }
    byte[] pdfBytes = receiptGatewayPort.generateReceiptPdf(order);
    boolean isCompleted = OrderStatus.COMPLETED.name().equalsIgnoreCase(order.status());
    String prefix = isCompleted ? "facture-" : "bon-de-retrait-";
    return new ReceiptDocument(pdfBytes, prefix + order.orderReference() + ".pdf");
  }

  @Override
  public ResendReceiptResult resendOrderReceipt(String identifier, CallerContext caller) {
    OrderDetails order = getOrderByReference(identifier);
    verifyReceiptDownloadAccess(order, caller);
    if (receiptGatewayPort == null) {
      throw new IllegalStateException("Receipt service is not configured");
    }
    boolean sent = receiptGatewayPort.resendReceiptEmail(identifier);
    return new ResendReceiptResult(sent, order.orderReference());
  }

  private void verifyReceiptDownloadAccess(OrderDetails order, CallerContext caller) {
    String role = caller != null ? caller.role() : null;
    String userId = caller != null ? caller.userId() : null;
    boolean isAllowedStatus =
        OrderStatus.PAID.name().equalsIgnoreCase(order.status())
            || OrderStatus.COMPLETED.name().equalsIgnoreCase(order.status());
    if (!isAllowedStatus) {
      throw new IllegalStateException(
          "Impossible de générer le bon de retrait : la commande n'a pas encore été réglée (statut actuel : "
              + order.status()
              + ")");
    }
    if (ROLE_ADMIN.equalsIgnoreCase(role)) {
      return;
    }
    if (userId != null && userId.equals(order.customerId())) {
      return;
    }
    throw new ForbiddenException(
        "Accès refusé : vous ne pouvez télécharger la preuve d'achat que pour vos propres commandes");
  }

  private void verifyOrderReadAccess(OrderDetails order, CallerContext caller) {
    String role = caller != null ? caller.role() : null;
    String userId = caller != null ? caller.userId() : null;
    String rawToken = caller != null ? caller.rawBearerToken() : null;
    if (ROLE_ADMIN.equalsIgnoreCase(role)) {
      return;
    }
    if (order != null && userId != null && userId.equals(order.customerId())) {
      return;
    }
    if (ROLE_MERCHANT.equalsIgnoreCase(role)) {
      verifyMerchantOwnsOrderStore(order, rawToken);
      return;
    }
    if (ROLE_CLIENT.equalsIgnoreCase(role)) {
      throw new ForbiddenException("Access denied: you can only consult your own orders");
    }
    throw new ForbiddenException("Access denied: you do not have permission to view this order");
  }

  @Override
  public boolean hasCustomerPurchasedInStore(
      String targetUserId, UUID storeUid, CallerContext caller) {
    verifySelfOrPrivileged(targetUserId, caller);
    if (caller != null && ROLE_MERCHANT.equalsIgnoreCase(caller.role())) {
      Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(caller.rawBearerToken());
      if (!merchantStoreUids.contains(storeUid)) {
        throw new ForbiddenException(
            "Access denied: merchants can only check purchases for their own stores");
      }
    }
    return hasCustomerPurchasedInStore(targetUserId, storeUid);
  }

  @Override
  public List<UUID> getCustomerPurchasedStoreUids(String targetUserId, CallerContext caller) {
    verifySelfOrPrivileged(targetUserId, caller);
    List<UUID> purchasedStores = getCustomerPurchasedStoreUids(targetUserId);
    if (caller != null && ROLE_MERCHANT.equalsIgnoreCase(caller.role())) {
      Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(caller.rawBearerToken());
      return purchasedStores.stream().filter(merchantStoreUids::contains).toList();
    }
    return purchasedStores;
  }

  private void verifySelfOrPrivileged(String targetUserId, CallerContext caller) {
    String callerRole = caller != null ? caller.role() : null;
    String callerUserId = caller != null ? caller.userId() : null;
    if (ROLE_CLIENT.equalsIgnoreCase(callerRole)
        && (callerUserId == null || !callerUserId.equals(targetUserId))) {
      throw new ForbiddenException("Access denied: clients can only query their own purchases");
    }
  }

  private record ReservedItem(UUID storeUid, UUID productUid, int quantity) {}
}
