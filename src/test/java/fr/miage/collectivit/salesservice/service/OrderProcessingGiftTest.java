package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.OrderProcessingService;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult.ReservedGiftItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyHoldPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import fr.miage.collectivit.salesservice.dto.CreateOrderItemRequest;
import fr.miage.collectivit.salesservice.dto.CreateOrderRequest;
import fr.miage.collectivit.salesservice.dto.OrderResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OrderProcessingGiftTest {

  @Mock private OrderPersistencePort orderRepository;
  @Mock private StoreGatewayPort storeClient;
  @Mock private ApplicationEventPublisherPort applicationEventPublisher;
  @Mock private PaymentTransactionPersistencePort paymentTransactionRepository;
  @Mock private WalletTransactionPersistencePort walletTransactionRepository;
  @Mock private LoyaltyHoldPort loyaltyHoldClient;

  private OrderProcessingService service;

  private final UUID storeUid = UUID.randomUUID();
  private final UUID productUid = UUID.randomUUID();
  private final UUID giftUid = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    service =
        new OrderProcessingService(
            orderRepository,
            storeClient,
            applicationEventPublisher,
            paymentTransactionRepository,
            walletTransactionRepository);
    ReflectionTestUtils.setField(service, "loyaltyHoldClient", loyaltyHoldClient);
  }

  @Test
  void createOrderWithZeroEuroGiftAndStoreProductCreatesHold() {
    when(storeClient.getProductPrice(storeUid, productUid))
        .thenReturn(java.util.Optional.of(new BigDecimal("10.00")));
    when(loyaltyHoldClient.createHold(any()))
        .thenReturn(
            new LoyaltyHoldResult(
                UUID.randomUUID(),
                "CMD-1",
                "user-1",
                new BigDecimal("150.0"),
                "ACTIVE",
                Instant.now().plusSeconds(1800),
                List.of(new ReservedGiftItem(storeUid, giftUid, "Mug", 150, 1))));
    when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    OrderResponse response =
        service.createOrder(
            new CreateOrderRequest(
                List.of(
                    new CreateOrderItemRequest(
                        storeUid,
                        "Boutique",
                        productUid,
                        "Pain",
                        new BigDecimal("10.00"),
                        1,
                        OrderItemType.PRODUCT),
                    new CreateOrderItemRequest(
                        storeUid,
                        "Boutique",
                        giftUid,
                        "Mug",
                        BigDecimal.ZERO,
                        1,
                        OrderItemType.GIFT)),
                null,
                "client@test.fr"),
            "user-1",
            "client@test.fr");

    assertThat(response.totalAmount()).isEqualByComparingTo("10.00");
    assertThat(response.totalPointsCost()).isEqualTo(150);
    assertThat(response.items()).hasSize(2);
    assertThat(response.items().get(1).itemType()).isEqualTo(OrderItemType.GIFT);
    verify(loyaltyHoldClient).createHold(any());
  }

  @Test
  void createOrderRejectsGiftWithoutStoreProduct() {
    assertThatThrownBy(
            () ->
                service.createOrder(
                    new CreateOrderRequest(
                        List.of(
                            new CreateOrderItemRequest(
                                storeUid,
                                "Boutique",
                                giftUid,
                                "Mug",
                                BigDecimal.ZERO,
                                1,
                                OrderItemType.GIFT)),
                        null,
                        "client@test.fr"),
                    "user-1",
                    "client@test.fr"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("requires at least one Click & Collect product from store");
  }

  @Test
  void createOrderRejectsGiftWithNonZeroPrice() {
    assertThatThrownBy(
            () ->
                service.createOrder(
                    new CreateOrderRequest(
                        List.of(
                            new CreateOrderItemRequest(
                                storeUid,
                                "Boutique",
                                giftUid,
                                "Mug",
                                new BigDecimal("5.00"),
                                1,
                                OrderItemType.GIFT)),
                        null,
                        "client@test.fr"),
                    "user-1",
                    "client@test.fr"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("0.00 EUR");
  }
}
