package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.OrderProcessingService;
import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.exception.StoreServiceUnavailableException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.CreateOrderCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderDetails;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderItemCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderStoreSummary;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.OrderPaidMessage;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderProcessingService Unit Tests (SLE-186)")
class OrderProcessingServiceTest {

  @Mock private OrderPersistencePort orderRepository;
  @Mock private StoreGatewayPort storeClient;
  @Mock private ApplicationEventPublisherPort applicationEventPublisher;
  @Mock private PaymentTransactionPersistencePort paymentTransactionRepository;
  @Mock private WalletTransactionPersistencePort walletTransactionRepository;

  private static final UUID STORE_UID_1 = UUID.fromString("11111111-1111-1111-1111-111111111001");
  private static final UUID STORE_UID_2 = UUID.fromString("11111111-1111-1111-1111-111111111002");
  private static final UUID STORE_UID_10 = UUID.fromString("11111111-1111-1111-1111-111111111010");
  private static final UUID STORE_UID_20 = UUID.fromString("11111111-1111-1111-1111-111111111020");
  private static final UUID STORE_UID_99 = UUID.fromString("11111111-1111-1111-1111-111111111099");

  private static final UUID PRODUCT_UID_1 = UUID.fromString("22222222-2222-2222-2222-222222222001");
  private static final UUID PRODUCT_UID_2 = UUID.fromString("22222222-2222-2222-2222-222222222002");
  private static final UUID PRODUCT_UID_3 = UUID.fromString("22222222-2222-2222-2222-222222222003");
  private static final UUID PRODUCT_UID_6 = UUID.fromString("22222222-2222-2222-2222-222222222006");
  private static final UUID PRODUCT_UID_10 =
      UUID.fromString("22222222-2222-2222-2222-222222222010");
  private static final UUID PRODUCT_UID_101 =
      UUID.fromString("22222222-2222-2222-2222-222222222101");
  private static final UUID PRODUCT_UID_102 =
      UUID.fromString("22222222-2222-2222-2222-222222222102");

  private OrderProcessingService orderProcessingService;

  @BeforeEach
  void setUp() {
    orderProcessingService =
        new OrderProcessingService(
            orderRepository,
            storeClient,
            applicationEventPublisher,
            paymentTransactionRepository,
            walletTransactionRepository);
  }

  @Test
  @DisplayName(
      "Should create multi-store order with calculated amounts, breakdown and PENDING_PAYMENT status")
  void shouldCreateOrderSuccessfully() {
    OrderItemCommand item1 =
        new OrderItemCommand(
            STORE_UID_1,
            "Boulangerie Le Moulin",
            PRODUCT_UID_2,
            "Baguette de Tradition",
            new BigDecimal("1.35"),
            2);
    OrderItemCommand item2 =
        new OrderItemCommand(
            STORE_UID_1,
            "Boulangerie Le Moulin",
            PRODUCT_UID_3,
            "Croissant Pur Beurre",
            new BigDecimal("1.60"),
            1);
    OrderItemCommand item3 =
        new OrderItemCommand(
            STORE_UID_2,
            "Librairie Le Furet",
            PRODUCT_UID_6,
            "Roman Best-Seller",
            new BigDecimal("22.00"),
            1);

    CreateOrderCommand request =
        new CreateOrderCommand(List.of(item1, item2, item3), "client@example.com");

    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_2))
        .thenReturn(Optional.of(new BigDecimal("1.35")));
    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_3))
        .thenReturn(Optional.of(new BigDecimal("1.60")));
    when(storeClient.getProductPrice(STORE_UID_2, PRODUCT_UID_6))
        .thenReturn(Optional.of(new BigDecimal("22.00")));

    when(orderRepository.save(any(Order.class)))
        .thenAnswer(
            invocation -> {
              Order o = invocation.getArgument(0);
              o.setId(101L);
              return o;
            });

    OrderDetails response =
        orderProcessingService.createOrder(request, "user-42", "auth@example.com", "CLI-JWT-42");

    assertThat(response).isNotNull();
    assertThat(response.uid()).isNotNull();
    assertThat(response.orderReference()).startsWith("CMD-CC-");
    assertThat(response.status()).isEqualTo(OrderStatus.PENDING_PAYMENT.name());
    // Total calculation: (1.35 * 2) + (1.60 * 1) + (22.00 * 1) = 2.70 + 1.60 + 22.00 = 26.30
    assertThat(response.totalAmount()).isEqualByComparingTo(new BigDecimal("26.30"));
    assertThat(response.currency()).isEqualTo("EUR");
    assertThat(response.expiresAt()).isAfter(Instant.now());
    assertThat(response.customerId()).isEqualTo("user-42");
    assertThat(response.customerEmail()).isEqualTo("auth@example.com");
    assertThat(response.clientCode()).isEqualTo("CLI-JWT-42");

    // Store summaries check
    assertThat(response.storeSummaries()).hasSize(2);

    // Store 1 breakdown
    var store1 =
        response.storeSummaries().stream()
            .filter(s -> s.storeUid().equals(STORE_UID_1))
            .findFirst()
            .orElseThrow();
    assertThat(store1.storeName()).isEqualTo("Boulangerie Le Moulin");
    assertThat(store1.subtotal()).isEqualByComparingTo(new BigDecimal("4.30"));
    assertThat(store1.itemCount()).isEqualTo(3);
    assertThat(store1.items()).hasSize(2);

    // Store 2 breakdown
    var store2 =
        response.storeSummaries().stream()
            .filter(s -> s.storeUid().equals(STORE_UID_2))
            .findFirst()
            .orElseThrow();
    assertThat(store2.storeName()).isEqualTo("Librairie Le Furet");
    assertThat(store2.subtotal()).isEqualByComparingTo(new BigDecimal("22.00"));
    assertThat(store2.itemCount()).isEqualTo(1);
    assertThat(store2.items()).hasSize(1);

    ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
    verify(orderRepository).save(orderCaptor.capture());
    Order captured = orderCaptor.getValue();
    assertThat(captured.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    assertThat(captured.getItems()).hasSize(3);

    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_2, -2);
    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_3, -1);
    verify(storeClient).updateStock(STORE_UID_2, PRODUCT_UID_6, -1);
  }

  @Test
  @DisplayName("Should throw IllegalArgumentException when items list is empty or null")
  void shouldRejectOrderWithEmptyItems() {
    CreateOrderCommand request = new CreateOrderCommand(List.of(), null);

    assertThatThrownBy(() -> orderProcessingService.createOrder(request, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("at least one item");
  }

  @Test
  @DisplayName("Should retrieve order by reference")
  void shouldGetOrderByReference() {
    Order order =
        Order.builder()
            .id(50L)
            .uid(UUID.randomUUID())
            .orderReference("CMD-CC-20261110-1234")
            .customerId("user-1")
            .customerEmail("client@example.com")
            .totalAmount(new BigDecimal("15.50"))
            .currency("EUR")
            .status(OrderStatus.PENDING_PAYMENT)
            .expiresAt(Instant.now().plusSeconds(1800))
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .items(new ArrayList<>())
            .build();

    OrderItem item =
        OrderItem.builder()
            .id(1L)
            .uid(UUID.randomUUID())
            .storeUid(STORE_UID_1)
            .storeName("Le Moulin")
            .productUid(PRODUCT_UID_2)
            .productName("Pain")
            .unitPrice(new BigDecimal("15.50"))
            .quantity(1)
            .totalPrice(new BigDecimal("15.50"))
            .build();
    order.addItem(item);

    when(orderRepository.findByOrderReference("CMD-CC-20261110-1234"))
        .thenReturn(Optional.of(order));

    OrderDetails response = orderProcessingService.getOrderByReference("CMD-CC-20261110-1234");

    assertThat(response.orderReference()).isEqualTo("CMD-CC-20261110-1234");
    assertThat(response.status()).isEqualTo("PENDING_PAYMENT");
    assertThat(response.totalAmount()).isEqualByComparingTo(new BigDecimal("15.50"));
    assertThat(response.items()).hasSize(1);
  }

  @Test
  @DisplayName("Should throw OrderNotFoundException when order reference does not exist")
  void shouldThrowWhenOrderNotFound() {
    when(orderRepository.findByOrderReference("UNKNOWN")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> orderProcessingService.getOrderByReference("UNKNOWN"))
        .isInstanceOf(OrderNotFoundException.class)
        .hasMessageContaining("UNKNOWN");
  }

  @Test
  @DisplayName("Should update order status to PAID")
  void shouldUpdateOrderStatusToPaid() {
    Order order =
        Order.builder()
            .id(50L)
            .orderReference("CMD-CC-20261110-1234")
            .status(OrderStatus.PENDING_PAYMENT)
            .totalAmount(new BigDecimal("15.50"))
            .currency("EUR")
            .expiresAt(Instant.now().plusSeconds(1800))
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .items(new ArrayList<>())
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-20261110-1234"))
        .thenReturn(Optional.of(order));
    when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));

    OrderDetails response =
        orderProcessingService.updateOrderStatus("CMD-CC-20261110-1234", "PAID");

    assertThat(response.status()).isEqualTo("PAID");
    verify(orderRepository).save(order);
  }

  @Test
  @DisplayName(
      "Should publish Kafka order paid event with store breakdowns when status changes to PAID (SLE-220)")
  void shouldPublishKafkaOrderPaidEventWhenStatusChangesToPaid() {
    OrderItem item1 =
        OrderItem.builder()
            .storeUid(STORE_UID_10)
            .storeName("Boulangerie")
            .productUid(PRODUCT_UID_1)
            .productName("Pain")
            .quantity(2)
            .unitPrice(new BigDecimal("1.50"))
            .totalPrice(new BigDecimal("3.00"))
            .build();
    OrderItem item2 =
        OrderItem.builder()
            .storeUid(STORE_UID_20)
            .storeName("Boucherie")
            .productUid(PRODUCT_UID_2)
            .productName("Steak")
            .quantity(1)
            .unitPrice(new BigDecimal("12.00"))
            .totalPrice(new BigDecimal("12.00"))
            .build();
    OrderItem item3 =
        OrderItem.builder()
            .storeUid(STORE_UID_10)
            .storeName("Boulangerie")
            .productUid(PRODUCT_UID_3)
            .productName("Croissant")
            .quantity(2)
            .unitPrice(new BigDecimal("1.00"))
            .totalPrice(new BigDecimal("2.00"))
            .build();

    Order order =
        Order.builder()
            .orderReference("CMD-CC-PAID-001")
            .customerId("user-777")
            .clientCode("k7P9xQ2")
            .status(OrderStatus.PENDING_PAYMENT)
            .totalAmount(new BigDecimal("17.00"))
            .currency("EUR")
            .items(new ArrayList<>(List.of(item1, item2, item3)))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-PAID-001")).thenReturn(Optional.of(order));
    when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));

    orderProcessingService.updateOrderStatus("CMD-CC-PAID-001", "PAID");

    ArgumentCaptor<OrderPaidMessage> captor = ArgumentCaptor.forClass(OrderPaidMessage.class);
    verify(applicationEventPublisher).publishOrderPaid(any(), captor.capture());

    OrderPaidMessage captured = captor.getValue();
    assertThat(captured).isNotNull();
    assertThat(captured.orderReference()).isEqualTo("CMD-CC-PAID-001");
    assertThat(captured.customerId()).isEqualTo("user-777");
    assertThat(captured.clientCode()).isEqualTo("k7P9xQ2");
    assertThat(captured.totalAmount()).isEqualByComparingTo(new BigDecimal("17.00"));
    assertThat(captured.currency()).isEqualTo("EUR");
    assertThat(captured.stores()).hasSize(2);

    var store10 =
        captured.stores().stream()
            .filter(s -> s.storeUid().equals(STORE_UID_10))
            .findFirst()
            .orElseThrow();
    assertThat(store10.storeName()).isEqualTo("Boulangerie");
    assertThat(store10.amount()).isEqualByComparingTo(new BigDecimal("5.00"));

    var store20 =
        captured.stores().stream()
            .filter(s -> s.storeUid().equals(STORE_UID_20))
            .findFirst()
            .orElseThrow();
    assertThat(store20.storeName()).isEqualTo("Boucherie");
    assertThat(store20.amount()).isEqualByComparingTo(new BigDecimal("12.00"));
  }

  @Test
  @DisplayName("Should throw IllegalArgumentException when updating status with unknown value")
  void shouldThrowWhenUpdatingInvalidStatus() {
    Order order =
        Order.builder().orderReference("CMD-CC-1").status(OrderStatus.PENDING_PAYMENT).build();

    when(orderRepository.findByOrderReference("CMD-CC-1")).thenReturn(Optional.of(order));

    assertThatThrownBy(() -> orderProcessingService.updateOrderStatus("CMD-CC-1", "INVALID_STATUS"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Invalid order status");
  }

  @Test
  @DisplayName("Should update order status to CANCELLED and EXPIRED and release stock")
  void shouldTransitionOrderStatusToCancelledAndExpired() {
    OrderItem item =
        OrderItem.builder()
            .storeUid(STORE_UID_1)
            .productUid(PRODUCT_UID_10)
            .productName("Item")
            .quantity(3)
            .unitPrice(new BigDecimal("5.00"))
            .totalPrice(new BigDecimal("15.00"))
            .build();
    Order order =
        Order.builder()
            .orderReference("CMD-CC-2")
            .status(OrderStatus.PENDING_PAYMENT)
            .items(new ArrayList<>(List.of(item)))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-2")).thenReturn(Optional.of(order));
    when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));

    OrderDetails cancelled = orderProcessingService.updateOrderStatus("CMD-CC-2", "CANCELLED");
    assertThat(cancelled.status()).isEqualTo("CANCELLED");
    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_10, 3);

    Order order2 =
        Order.builder()
            .orderReference("CMD-CC-3")
            .status(OrderStatus.PENDING_PAYMENT)
            .items(new ArrayList<>(List.of(item)))
            .build();
    when(orderRepository.findByOrderReference("CMD-CC-3")).thenReturn(Optional.of(order2));

    OrderDetails expired = orderProcessingService.updateOrderStatus("CMD-CC-3", "EXPIRED");
    assertThat(expired.status()).isEqualTo("EXPIRED");
  }

  @Test
  @DisplayName(
      "Should throw IllegalStateException when transitioning from terminal CANCELLED status")
  void shouldThrowWhenTransitioningFromTerminalStatus() {
    Order cancelledOrder =
        Order.builder()
            .orderReference("CMD-CC-TERMINAL")
            .status(OrderStatus.CANCELLED)
            .items(new ArrayList<>())
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-TERMINAL"))
        .thenReturn(Optional.of(cancelledOrder));

    assertThatThrownBy(() -> orderProcessingService.updateOrderStatus("CMD-CC-TERMINAL", "PAID"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Cannot change status of an order");
  }

  @Test
  @DisplayName("Should reject order creation when unit price does not match store price")
  void shouldRejectOrderCreationWhenPriceMismatched() {
    OrderItemCommand tamperedItem =
        new OrderItemCommand(
            STORE_UID_1, "Store 1", PRODUCT_UID_10, "Expensive Product", new BigDecimal("0.01"), 1);
    CreateOrderCommand request = new CreateOrderCommand(List.of(tamperedItem), "test@test.fr");

    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_10))
        .thenReturn(Optional.of(new BigDecimal("59.99")));

    assertThatThrownBy(() -> orderProcessingService.createOrder(request, "cust-1", "test@test.fr"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Price mismatch");
  }

  @Test
  @DisplayName("Should reject order creation when unit price is null or non-positive")
  void shouldRejectOrderCreationWhenUnitPriceNonPositive() {
    OrderItemCommand zeroPriceItem =
        new OrderItemCommand(
            STORE_UID_1, "Store 1", PRODUCT_UID_10, "Free Product", BigDecimal.ZERO, 1);
    CreateOrderCommand request = new CreateOrderCommand(List.of(zeroPriceItem), "test@test.fr");

    assertThatThrownBy(() -> orderProcessingService.createOrder(request, "cust-1", "test@test.fr"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Unit price must be strictly positive");
  }

  @Test
  @DisplayName("Should rollback previously reserved items when subsequent reservation fails")
  void shouldRollbackStockWhenReservationFails() {
    OrderItemCommand item1 =
        new OrderItemCommand(
            STORE_UID_1, "Store 1", PRODUCT_UID_101, "P1", new BigDecimal("5.00"), 2);
    OrderItemCommand item2 =
        new OrderItemCommand(
            STORE_UID_1, "Store 1", PRODUCT_UID_102, "P2", new BigDecimal("10.00"), 1);

    CreateOrderCommand request = new CreateOrderCommand(List.of(item1, item2), null);

    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_101))
        .thenReturn(Optional.of(new BigDecimal("5.00")));
    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_102))
        .thenReturn(Optional.of(new BigDecimal("10.00")));
    doNothing().when(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_101, -2);
    doNothing().when(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_101, 2);
    doThrow(new RuntimeException("Insufficient stock on P2"))
        .when(storeClient)
        .updateStock(STORE_UID_1, PRODUCT_UID_102, -1);

    assertThatThrownBy(() -> orderProcessingService.createOrder(request, "user-1", "user@test.fr"))
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("Insufficient stock on P2");

    // item1 was reserved (-2), then rolled back (+2)
    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_101, -2);
    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_101, 2);
  }

  @Test
  @DisplayName("Should fallback to payload customerEmail when authenticated email is null or blank")
  void shouldFallbackToPayloadEmail() {
    OrderItemCommand item =
        new OrderItemCommand(
            STORE_UID_1, "Store", PRODUCT_UID_2, "Product", new BigDecimal("10.00"), 1);
    CreateOrderCommand request = new CreateOrderCommand(List.of(item), "guest@fallback.com");

    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_2))
        .thenReturn(Optional.of(new BigDecimal("10.00")));
    when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));

    OrderDetails response = orderProcessingService.createOrder(request, null, "   ");

    assertThat(response.customerId()).isNull();
    assertThat(response.customerEmail()).isEqualTo("guest@fallback.com");
  }

  @Test
  @DisplayName("Should fail closed when Store Service cannot verify product price")
  void shouldFailClosedWhenStorePriceUnavailable() {
    OrderItemCommand item =
        new OrderItemCommand(
            STORE_UID_1, "Store", PRODUCT_UID_2, "Product", new BigDecimal("10.00"), 1);
    CreateOrderCommand request = new CreateOrderCommand(List.of(item), "client@test.fr");

    when(storeClient.getProductPrice(STORE_UID_1, PRODUCT_UID_2)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> orderProcessingService.createOrder(request, "cust-1", "client@test.fr", "CLI-1"))
        .isInstanceOf(StoreServiceUnavailableException.class)
        .hasMessageContaining("Unable to verify price");
  }

  @Test
  @DisplayName("Should reject payment settlement verification when no payment covers order total")
  void shouldRejectUnpaidOrderSettlementVerification() {
    java.util.UUID uid = java.util.UUID.randomUUID();
    Order order =
        Order.builder()
            .uid(uid)
            .orderReference("CMD-CC-UNPAID")
            .totalAmount(new BigDecimal("25.00"))
            .status(OrderStatus.PENDING_PAYMENT)
            .build();
    when(orderRepository.findByOrderReference("CMD-CC-UNPAID")).thenReturn(Optional.of(order));
    when(paymentTransactionRepository.sumApprovedAmountByReferences(
            List.of("CMD-CC-UNPAID", uid.toString())))
        .thenReturn(BigDecimal.ZERO);
    when(walletTransactionRepository.sumAmountByOrderReferenceAndType(
            "CMD-CC-UNPAID", WalletTransactionType.DEBIT))
        .thenReturn(new BigDecimal("10.00"));

    assertThatThrownBy(() -> orderProcessingService.verifyOrderPaymentSettled("CMD-CC-UNPAID"))
        .isInstanceOf(ForbiddenException.class)
        .hasMessageContaining("Payment proof required");
  }

  @Test
  @DisplayName("Should accept payment settlement verification for mixed card and wallet payments")
  void shouldAcceptMixedPaymentSettlementVerification() {
    java.util.UUID uid = java.util.UUID.randomUUID();
    Order order =
        Order.builder()
            .uid(uid)
            .orderReference("CMD-CC-MIXED")
            .totalAmount(new BigDecimal("25.00"))
            .status(OrderStatus.PENDING_PAYMENT)
            .build();
    when(orderRepository.findByOrderReference("CMD-CC-MIXED")).thenReturn(Optional.of(order));
    when(paymentTransactionRepository.sumApprovedAmountByReferences(
            List.of("CMD-CC-MIXED", uid.toString())))
        .thenReturn(new BigDecimal("15.00"));
    when(walletTransactionRepository.sumAmountByOrderReferenceAndType(
            "CMD-CC-MIXED", WalletTransactionType.DEBIT))
        .thenReturn(new BigDecimal("10.00"));

    orderProcessingService.verifyOrderPaymentSettled("CMD-CC-MIXED");
  }

  @Test
  @DisplayName("Should reject MERCHANT access when merchant does not own any store in the order")
  void shouldRejectMerchantNotOwningOrderStore() {
    OrderStoreSummary summary =
        new OrderStoreSummary(
            STORE_UID_99,
            "Other Store",
            new BigDecimal("10.00"),
            1,
            List.of(),
            null,
            null,
            null,
            null);
    OrderDetails order =
        new OrderDetails(
            UUID.randomUUID(),
            "CMD-CC-IDOR",
            "cust-1",
            "client@test.fr",
            null,
            new BigDecimal("10.00"),
            "EUR",
            "PENDING_PAYMENT",
            Instant.now().plusSeconds(1800),
            Instant.now(),
            List.of(summary),
            List.of(),
            null,
            null,
            0,
            BigDecimal.ZERO,
            List.of());
    when(storeClient.getMerchantStoreUids("merchant-jwt"))
        .thenReturn(Set.of(STORE_UID_1, STORE_UID_2));

    assertThatThrownBy(
            () -> orderProcessingService.verifyMerchantOwnsOrderStore(order, "merchant-jwt"))
        .isInstanceOf(ForbiddenException.class)
        .hasMessageContaining("own stores");
  }

  @Test
  @DisplayName("Should expire stale PENDING_PAYMENT orders and release reserved stock")
  void shouldExpirePendingOrdersAndReleaseStock() {
    OrderItem item =
        OrderItem.builder()
            .uid(UUID.randomUUID())
            .storeUid(STORE_UID_1)
            .productUid(PRODUCT_UID_1)
            .quantity(3)
            .unitPrice(new BigDecimal("10.00"))
            .totalPrice(new BigDecimal("30.00"))
            .build();
    Order staleOrder =
        Order.builder()
            .uid(UUID.randomUUID())
            .orderReference("CMD-CC-EXPIRED-1")
            .status(OrderStatus.PENDING_PAYMENT)
            .expiresAt(Instant.now().minusSeconds(60))
            .items(List.of(item))
            .build();

    when(orderRepository.findByStatusAndExpiresAtBefore(
            org.mockito.ArgumentMatchers.eq(OrderStatus.PENDING_PAYMENT), any(Instant.class)))
        .thenReturn(List.of(staleOrder));

    orderProcessingService.expirePendingOrders();

    assertThat(staleOrder.getStatus()).isEqualTo(OrderStatus.EXPIRED);
    verify(storeClient).updateStock(STORE_UID_1, PRODUCT_UID_1, 3);
    verify(orderRepository).saveAll(List.of(staleOrder));
  }

  @Test
  @DisplayName("getOrders should not throw NPE when an order item has null storeUid")
  void shouldListOrdersWhenItemHasNullStoreUid() {
    OrderItem item =
        OrderItem.builder()
            .uid(UUID.randomUUID())
            .storeUid(null)
            .storeName("Legacy Store")
            .productUid(PRODUCT_UID_1)
            .productName("Pain")
            .quantity(1)
            .unitPrice(new BigDecimal("2.50"))
            .totalPrice(new BigDecimal("2.50"))
            .build();
    Order order =
        Order.builder()
            .id(1L)
            .uid(UUID.randomUUID())
            .orderReference("CMD-CC-LEGACY-1")
            .customerId("cust-1")
            .totalAmount(new BigDecimal("2.50"))
            .currency("EUR")
            .status(OrderStatus.PAID)
            .items(List.of(item))
            .build();

    when(orderRepository.findByCustomerIdOrderByCreatedAtDesc("cust-1")).thenReturn(List.of(order));

    List<OrderDetails> result = orderProcessingService.getOrders("cust-1", "CLIENT");

    assertThat(result).hasSize(1);
    assertThat(result.getFirst().storeSummaries()).hasSize(1);
    assertThat(result.getFirst().storeSummaries().getFirst().storeUid()).isNull();
  }
}
