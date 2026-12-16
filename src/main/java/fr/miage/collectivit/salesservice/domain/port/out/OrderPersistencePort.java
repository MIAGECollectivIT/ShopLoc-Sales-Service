package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@SuppressWarnings("PMD.TooManyMethods")
public interface OrderPersistencePort {

  Order save(Order order);

  List<Order> saveAll(List<Order> orders);

  Optional<Order> findById(Long id);

  Optional<Order> findByUid(UUID uid);

  Optional<Order> findByOrderReference(String orderReference);

  List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId);

  DomainPage<Order> findByCustomerIdOrderByCreatedAtDesc(
      String customerId, DomainPageRequest pageRequest);

  List<Order> findAll();

  DomainPage<Order> findAll(DomainPageRequest pageRequest);

  List<Order> findByStatusAndExpiresAtBefore(OrderStatus status, Instant expiresAt);

  boolean existsSettledOrderForCustomerAndStore(String customerId, UUID storeUid);

  List<UUID> findSettledStoreUidsByCustomerId(String customerId);

  List<Order> findSettledOrdersByStoreUid(UUID storeUid);

  Map<String, Instant> findLastPurchaseByCustomerBetween(Instant fromInstant, Instant toExclusive);

  List<Order> findOrdersCreatedBetween(Instant fromInstant, Instant toExclusive);
}
