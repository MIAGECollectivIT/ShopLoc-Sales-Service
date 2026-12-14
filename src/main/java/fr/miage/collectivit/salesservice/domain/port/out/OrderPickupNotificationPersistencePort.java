package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderPickupNotificationPersistencePort {

  OrderPickupNotification save(OrderPickupNotification notification);

  List<OrderPickupNotification> findTop30ByCustomerIdOrderByCreatedAtDesc(String customerId);

  Optional<OrderPickupNotification> findByUid(UUID uid);

  int markAllAsReadByCustomerId(String customerId, Instant readAt);
}
