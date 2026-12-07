package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.OrderPickupNotificationService;
import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPickupNotificationPersistencePort;
import fr.miage.collectivit.salesservice.dto.OrderPickupNotificationResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
@DisplayName("OrderPickupNotificationService Unit Tests (SLE-52)")
class OrderPickupNotificationServiceTest {

  private static final UUID STORE_A = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Mock private OrderPickupNotificationPersistencePort notificationRepository;

  private OrderPickupNotificationService service;

  @BeforeEach
  void setUp() {
    service = new OrderPickupNotificationService(notificationRepository);
  }

  @Test
  @DisplayName("recordCustomerNotification should persist ORDER_READY and DEADLINE_UPDATED")
  void shouldRecordCustomerNotification() {
    Order order =
        Order.builder()
            .id(1L)
            .uid(UUID.randomUUID())
            .orderReference("CMD-CC-20261207-0001")
            .customerId("cust-123")
            .build();
    Instant deadline = Instant.now().plus(3, ChronoUnit.HOURS);

    when(notificationRepository.save(any(OrderPickupNotification.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    service.recordCustomerNotification(order, STORE_A, "Boulangerie", deadline, false);
    service.recordCustomerNotification(order, STORE_A, "Boulangerie", deadline, true);

    ArgumentCaptor<OrderPickupNotification> captor =
        ArgumentCaptor.forClass(OrderPickupNotification.class);
    verify(notificationRepository, org.mockito.Mockito.times(2)).save(captor.capture());

    List<OrderPickupNotification> saved = captor.getAllValues();
    assertThat(saved.get(0).getNotificationType()).isEqualTo("ORDER_READY");
    assertThat(saved.get(1).getNotificationType()).isEqualTo("DEADLINE_UPDATED");
  }

  @Test
  @DisplayName(
      "markNotificationRead should mark notification read for owner and reject foreign user")
  void shouldMarkNotificationReadAndEnforceOwnership() {
    UUID notifUid = UUID.randomUUID();
    OrderPickupNotification notif =
        OrderPickupNotification.builder()
            .id(1L)
            .uid(notifUid)
            .customerId("cust-123")
            .orderReference("CMD-CC-1")
            .storeUid(STORE_A)
            .storeName("Boulangerie")
            .notificationType("ORDER_READY")
            .title("Prête")
            .message("Votre commande est prête")
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .createdAt(Instant.now())
            .build();

    when(notificationRepository.findByUid(notifUid)).thenReturn(Optional.of(notif));
    when(notificationRepository.save(any(OrderPickupNotification.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    assertThatThrownBy(() -> service.markNotificationRead("other-user", notifUid))
        .isInstanceOf(ForbiddenException.class);

    OrderPickupNotificationResponse updated = service.markNotificationRead("cust-123", notifUid);
    assertThat(updated.read()).isTrue();
    assertThat(updated.readAt()).isNotNull();
  }
}
