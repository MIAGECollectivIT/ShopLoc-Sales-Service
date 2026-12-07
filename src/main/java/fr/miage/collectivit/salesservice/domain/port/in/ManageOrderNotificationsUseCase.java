package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Inbound port (Use Case) for customer in-app pickup notifications. */
public interface ManageOrderNotificationsUseCase {

  void recordCustomerNotification(RecordNotificationCommand command);

  void recordCustomerNotification(
      Order order,
      UUID storeUid,
      String storeName,
      Instant pickupDeadline,
      boolean isDeadlineUpdate);

  List<OrderPickupNotification> findCustomerNotifications(String customerId);

  OrderPickupNotification markNotificationRead(String customerId, UUID notificationUid);

  int markAllNotificationsRead(String customerId);

  record RecordNotificationCommand(
      String customerId,
      String orderReference,
      UUID storeUid,
      String storeName,
      String notificationType,
      String title,
      String message,
      Instant pickupDeadline) {}
}
