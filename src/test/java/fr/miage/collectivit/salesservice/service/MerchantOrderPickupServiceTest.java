package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.MerchantOrderPickupService;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase.MerchantStoreOrder;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort.OrderReadyNotification;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantOrderPickupService Unit Tests (SLE-52)")
class MerchantOrderPickupServiceTest {

  private static final UUID STORE_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID STORE_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
  private static final UUID PROD_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID PROD_2 = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

  @Mock private OrderPersistencePort orderRepository;
  @Mock private OrderStorePickupPersistencePort orderStorePickupRepository;
  @Mock private ManageOrderNotificationsUseCase notificationService;
  @Mock private ApplicationEventPublisherPort eventPublisher;

  private MerchantOrderPickupService service;

  @BeforeEach
  void setUp() {
    service =
        new MerchantOrderPickupService(
            orderRepository, orderStorePickupRepository, notificationService, eventPublisher);
  }

  private Order buildMultiStorePaidOrder(String reference) {
    Instant now = Instant.now();
    Order order =
        Order.builder()
            .id(42L)
            .uid(UUID.randomUUID())
            .orderReference(reference)
            .customerId("cust-123")
            .customerEmail("citoyen@lille.fr")
            .clientCode("ABC1234")
            .totalAmount(new BigDecimal("17.70"))
            .currency("EUR")
            .status(OrderStatus.PAID)
            .expiresAt(now.plus(30, ChronoUnit.MINUTES))
            .createdAt(now.minus(15, ChronoUnit.MINUTES))
            .updatedAt(now.minus(10, ChronoUnit.MINUTES))
            .items(new ArrayList<>())
            .build();

    order.addItem(
        OrderItem.builder()
            .uid(UUID.randomUUID())
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .productUid(PROD_1)
            .productName("Baguette Tradition")
            .unitPrice(new BigDecimal("1.35"))
            .quantity(2)
            .totalPrice(new BigDecimal("2.70"))
            .itemType(OrderItemType.PRODUCT)
            .pointsCost(0)
            .build());

    order.addItem(
        OrderItem.builder()
            .uid(UUID.randomUUID())
            .storeUid(STORE_B)
            .storeName("Caviste Grand Place")
            .productUid(PROD_2)
            .productName("Bouteille Bio")
            .unitPrice(new BigDecimal("15.00"))
            .quantity(1)
            .totalPrice(new BigDecimal("15.00"))
            .itemType(OrderItemType.PRODUCT)
            .pointsCost(0)
            .build());

    return order;
  }

  @Test
  @DisplayName(
      "getStoreOrders should return only items and subtotal belonging to the requested storeUid")
  void shouldListStoreOrdersFilteredStrictlyByStoreUid() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-0001");
    when(orderRepository.findSettledOrdersByStoreUid(STORE_A)).thenReturn(List.of(order));
    when(orderStorePickupRepository.findByOrderIdInAndStoreUid(List.of(42L), STORE_A))
        .thenReturn(List.of());

    List<MerchantStoreOrder> results = service.getStoreOrders(STORE_A, null);

    assertThat(results).hasSize(1);
    MerchantStoreOrder dto = results.get(0);
    assertThat(dto.orderReference()).isEqualTo("CMD-CC-20261207-0001");
    assertThat(dto.customerEmail()).isEqualTo("citoyen@lille.fr");
    assertThat(dto.storeUid()).isEqualTo(STORE_A);
    assertThat(dto.storeName()).isEqualTo("Boulangerie du Centre");
    assertThat(dto.pickupStatus()).isEqualTo(StorePickupStatus.PENDING_PREPARATION.name());
    assertThat(dto.storeSubtotal()).isEqualByComparingTo("2.70");
    assertThat(dto.storeItemCount()).isEqualTo(2);
    assertThat(dto.items()).hasSize(1);
    assertThat(dto.items().get(0).productName()).isEqualTo("Baguette Tradition");
  }

  @Test
  @DisplayName(
      "validateStoreOrderReady should save READY_FOR_PICKUP, delegate in-app notification and emit event")
  void shouldValidateStoreOrderReadyWithPickupDeadlineAndEmitEvent() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-0002");
    Instant deadline = Instant.now().plus(4, ChronoUnit.HOURS);

    when(orderRepository.findByOrderReference("CMD-CC-20261207-0002"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_A))
        .thenReturn(Optional.empty());
    when(orderStorePickupRepository.existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
            eq(STORE_A), anyString(), eq(StorePickupStatus.READY_FOR_PICKUP)))
        .thenReturn(true, false);
    when(orderStorePickupRepository.save(any(OrderStorePickup.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    MerchantStoreOrder res =
        service.validateStoreOrderReady(STORE_A, "CMD-CC-20261207-0002", deadline);

    assertThat(res.pickupStatus()).isEqualTo(StorePickupStatus.READY_FOR_PICKUP.name());
    assertThat(res.pickupDeadline()).isEqualTo(deadline);
    assertThat(res.validatedAt()).isNotNull();

    ArgumentCaptor<OrderStorePickup> pickupCaptor = ArgumentCaptor.forClass(OrderStorePickup.class);
    verify(orderStorePickupRepository).save(pickupCaptor.capture());
    assertThat(pickupCaptor.getValue().getPickupCode()).matches("^[A-Z0-9]{6}$");

    verify(notificationService)
        .recordCustomerNotification(order, STORE_A, "Boulangerie du Centre", deadline, false);

    ArgumentCaptor<OrderReadyNotification> eventCaptor =
        ArgumentCaptor.forClass(OrderReadyNotification.class);
    verify(eventPublisher).publishOrderReadyForPickup(eventCaptor.capture());
    OrderReadyNotification published = eventCaptor.getValue();
    assertThat(published.orderReference()).isEqualTo("CMD-CC-20261207-0002");
    assertThat(published.storeUid()).isEqualTo(STORE_A);
    assertThat(published.pickupDeadline()).isEqualTo(deadline);
    assertThat(published.deadlineUpdated()).isFalse();
  }

  @Test
  @DisplayName(
      "validateStoreOrderReady should allow extending deadline when already READY_FOR_PICKUP")
  void shouldAllowExtendingPickupDeadlineAndPublishDeadlineUpdatedEvent() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-0003");
    Instant initialDeadline = Instant.now().plus(2, ChronoUnit.HOURS);
    Instant extendedDeadline = Instant.now().plus(24, ChronoUnit.HOURS);

    OrderStorePickup existing =
        OrderStorePickup.builder()
            .id(10L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .status(StorePickupStatus.READY_FOR_PICKUP)
            .pickupDeadline(initialDeadline)
            .pickupCode("AB12CD")
            .validatedAt(Instant.now().minus(1, ChronoUnit.HOURS))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-20261207-0003"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_A))
        .thenReturn(Optional.of(existing));
    when(orderStorePickupRepository.save(any(OrderStorePickup.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    MerchantStoreOrder res =
        service.validateStoreOrderReady(STORE_A, "CMD-CC-20261207-0003", extendedDeadline);

    assertThat(res.pickupStatus()).isEqualTo(StorePickupStatus.READY_FOR_PICKUP.name());
    assertThat(res.pickupDeadline()).isEqualTo(extendedDeadline);
    assertThat(existing.getPickupCode()).isEqualTo("AB12CD");

    verify(notificationService)
        .recordCustomerNotification(
            order, STORE_A, "Boulangerie du Centre", extendedDeadline, true);

    ArgumentCaptor<OrderReadyNotification> eventCaptor =
        ArgumentCaptor.forClass(OrderReadyNotification.class);
    verify(eventPublisher).publishOrderReadyForPickup(eventCaptor.capture());
    assertThat(eventCaptor.getValue().deadlineUpdated()).isTrue();
  }

  @Test
  @DisplayName("validateStoreOrderReady should reject past or null pickupDeadline")
  void shouldRejectPastOrNullPickupDeadline() {
    Instant past = Instant.now().minus(5, ChronoUnit.MINUTES);

    assertThatThrownBy(() -> service.validateStoreOrderReady(STORE_A, "CMD-CC-1", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("obligatoire");

    assertThatThrownBy(() -> service.validateStoreOrderReady(STORE_A, "CMD-CC-1", past))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("futur");

    verify(eventPublisher, never()).publishOrderReadyForPickup(any());
  }

  @Test
  @DisplayName("validateStoreOrderReady should reject order that is not in PAID status")
  void shouldRejectValidationWhenOrderNotPaid() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-UNPAID");
    order.setStatus(OrderStatus.PENDING_PAYMENT);
    when(orderRepository.findByOrderReference("CMD-CC-20261207-UNPAID"))
        .thenReturn(Optional.of(order));

    Instant future = Instant.now().plus(3, ChronoUnit.HOURS);

    assertThatThrownBy(
            () -> service.validateStoreOrderReady(STORE_A, "CMD-CC-20261207-UNPAID", future))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName(
      "markStoreOrderPickedUp should keep Order PAID when another store in the order has not been picked up yet")
  void shouldKeepOrderPaidWhenOtherStoreNotPickedUp() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-PARTIAL");
    OrderStorePickup pickupA =
        OrderStorePickup.builder()
            .id(11L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .status(StorePickupStatus.READY_FOR_PICKUP)
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .pickupCode("PK42XY")
            .validatedAt(Instant.now().minus(10, ChronoUnit.MINUTES))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-20261207-PARTIAL"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_A))
        .thenReturn(Optional.of(pickupA));
    when(orderStorePickupRepository.save(any(OrderStorePickup.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(orderStorePickupRepository.findByOrderId(42L)).thenReturn(List.of(pickupA));

    MerchantStoreOrder res =
        service.markStoreOrderPickedUp(STORE_A, "CMD-CC-20261207-PARTIAL", " pk42xy ");

    assertThat(res.pickupStatus()).isEqualTo(StorePickupStatus.PICKED_UP.name());
    assertThat(res.pickedUpAt()).isNotNull();
    assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    verify(orderRepository, never()).save(order);
  }

  @Test
  @DisplayName(
      "markStoreOrderPickedUp should transition Order to COMPLETED when all stores are PICKED_UP")
  void shouldCompleteOrderWhenAllStoresPickedUp() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-FULL");
    OrderStorePickup pickupA =
        OrderStorePickup.builder()
            .id(11L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .status(StorePickupStatus.PICKED_UP)
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .pickedUpAt(Instant.now().minus(5, ChronoUnit.MINUTES))
            .build();
    OrderStorePickup pickupB =
        OrderStorePickup.builder()
            .id(12L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_B)
            .storeName("Caviste Grand Place")
            .status(StorePickupStatus.READY_FOR_PICKUP)
            .pickupDeadline(Instant.now().plus(3, ChronoUnit.HOURS))
            .pickupCode("FULL99")
            .validatedAt(Instant.now().minus(20, ChronoUnit.MINUTES))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-20261207-FULL"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_B))
        .thenReturn(Optional.of(pickupB));
    when(orderStorePickupRepository.save(any(OrderStorePickup.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(orderStorePickupRepository.findByOrderId(42L)).thenReturn(List.of(pickupA, pickupB));
    when(orderRepository.save(order)).thenReturn(order);

    MerchantStoreOrder res =
        service.markStoreOrderPickedUp(STORE_B, "CMD-CC-20261207-FULL", "FULL99");

    assertThat(res.pickupStatus()).isEqualTo(StorePickupStatus.PICKED_UP.name());
    assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
    verify(orderRepository).save(order);
  }

  @Test
  @DisplayName(
      "markStoreOrderPickedUp should reject pickup when store order has not been validated as READY_FOR_PICKUP")
  void shouldRejectPickupWhenNotReady() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-NOTREADY");
    when(orderRepository.findByOrderReference("CMD-CC-20261207-NOTREADY"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_A))
        .thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.markStoreOrderPickedUp(STORE_A, "CMD-CC-20261207-NOTREADY", "CODE01"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("markStoreOrderPickedUp should reject invalid or missing pickup code")
  void shouldRejectPickupWhenCodeIsInvalidOrMissing() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-BADCODE");
    OrderStorePickup pickupA =
        OrderStorePickup.builder()
            .id(11L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .status(StorePickupStatus.READY_FOR_PICKUP)
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .pickupCode("VALID1")
            .validatedAt(Instant.now().minus(10, ChronoUnit.MINUTES))
            .build();

    when(orderRepository.findByOrderReference("CMD-CC-20261207-BADCODE"))
        .thenReturn(Optional.of(order));
    when(orderStorePickupRepository.findByOrderIdAndStoreUid(42L, STORE_A))
        .thenReturn(Optional.of(pickupA));

    assertThatThrownBy(
            () -> service.markStoreOrderPickedUp(STORE_A, "CMD-CC-20261207-BADCODE", "WRONG1"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> service.markStoreOrderPickedUp(STORE_A, "CMD-CC-20261207-BADCODE", "   "))
        .isInstanceOf(IllegalArgumentException.class);
    verify(orderStorePickupRepository, never()).save(any());
  }

  @Test
  @DisplayName(
      "lookupStoreOrderByPickupCode should return matching READY_FOR_PICKUP order for store")
  void shouldLookupStoreOrderByPickupCode() {
    Order order = buildMultiStorePaidOrder("CMD-CC-20261207-LOOKUP");
    OrderStorePickup pickupA =
        OrderStorePickup.builder()
            .id(11L)
            .uid(UUID.randomUUID())
            .order(order)
            .storeUid(STORE_A)
            .storeName("Boulangerie du Centre")
            .status(StorePickupStatus.READY_FOR_PICKUP)
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .pickupCode("LK88AZ")
            .validatedAt(Instant.now().minus(10, ChronoUnit.MINUTES))
            .build();

    when(orderStorePickupRepository.findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
            STORE_A, "LK88AZ", StorePickupStatus.READY_FOR_PICKUP))
        .thenReturn(Optional.of(pickupA));

    MerchantStoreOrder res = service.lookupStoreOrderByPickupCode(STORE_A, " lk88az ");

    assertThat(res.orderReference()).isEqualTo("CMD-CC-20261207-LOOKUP");
    assertThat(res.storeUid()).isEqualTo(STORE_A);
    assertThat(res.pickupStatus()).isEqualTo(StorePickupStatus.READY_FOR_PICKUP.name());
  }

  @Test
  @DisplayName(
      "lookupStoreOrderByPickupCode should throw OrderNotFoundException when no ready pickup matches code")
  void shouldThrowOrderNotFoundWhenLookupCodeUnknown() {
    when(orderStorePickupRepository.findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
            STORE_A, "NOPE99", StorePickupStatus.READY_FOR_PICKUP))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.lookupStoreOrderByPickupCode(STORE_A, "NOPE99"))
        .isInstanceOf(OrderNotFoundException.class);
  }
}
