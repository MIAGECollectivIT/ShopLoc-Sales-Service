package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPickupNotificationPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PickupPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderPickupNotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderPickupNotificationPersistenceAdapter
    implements OrderPickupNotificationPersistencePort {

  private final OrderPickupNotificationRepository repository;
  private final PickupPersistenceMapper mapper;

  @Override
  public OrderPickupNotification save(OrderPickupNotification notification) {
    return mapper.toDomainNotification(repository.save(mapper.toEntityNotification(notification)));
  }

  @Override
  public List<OrderPickupNotification> findTop30ByCustomerIdOrderByCreatedAtDesc(
      String customerId) {
    return repository.findTop30ByCustomerIdOrderByCreatedAtDesc(customerId).stream()
        .map(mapper::toDomainNotification)
        .toList();
  }

  @Override
  public Optional<OrderPickupNotification> findByUid(UUID uid) {
    return repository.findByUid(uid).map(mapper::toDomainNotification);
  }

  @Override
  public int markAllAsReadByCustomerId(String customerId, Instant readAt) {
    return repository.markAllAsReadByCustomerId(customerId, readAt);
  }
}
