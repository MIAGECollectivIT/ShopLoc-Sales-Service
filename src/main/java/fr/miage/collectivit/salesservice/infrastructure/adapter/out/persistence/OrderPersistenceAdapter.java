package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.OrderPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PagePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@SuppressWarnings("PMD.TooManyMethods")
public class OrderPersistenceAdapter implements OrderPersistencePort {

  private final OrderRepository orderRepository;
  private final OrderPersistenceMapper mapper;

  @Override
  public Order save(Order order) {
    return mapper.toDomain(orderRepository.save(mapper.toEntity(order)));
  }

  @Override
  public List<Order> saveAll(List<Order> orders) {
    return mapper.toDomainList(
        orderRepository.saveAll(orders.stream().map(mapper::toEntity).toList()));
  }

  @Override
  public Optional<Order> findById(Long id) {
    return orderRepository.findById(id).map(mapper::toDomain);
  }

  @Override
  public Optional<Order> findByUid(UUID uid) {
    return orderRepository.findByUid(uid).map(mapper::toDomain);
  }

  @Override
  public Optional<Order> findByOrderReference(String orderReference) {
    return orderRepository.findByOrderReference(orderReference).map(mapper::toDomain);
  }

  @Override
  public List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId) {
    return mapper.toDomainList(orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId));
  }

  @Override
  public DomainPage<Order> findByCustomerIdOrderByCreatedAtDesc(
      String customerId, DomainPageRequest pageRequest) {
    return PagePersistenceMapper.toDomainPage(
        orderRepository.findByCustomerIdOrderByCreatedAtDesc(
            customerId, PagePersistenceMapper.toPageable(pageRequest)),
        mapper::toDomain);
  }

  @Override
  public List<Order> findAll() {
    return mapper.toDomainList(orderRepository.findAll());
  }

  @Override
  public DomainPage<Order> findAll(DomainPageRequest pageRequest) {
    return PagePersistenceMapper.toDomainPage(
        orderRepository.findAll(PagePersistenceMapper.toPageable(pageRequest)), mapper::toDomain);
  }

  @Override
  public List<Order> findByStatusAndExpiresAtBefore(OrderStatus status, Instant expiresAt) {
    return mapper.toDomainList(orderRepository.findByStatusAndExpiresAtBefore(status, expiresAt));
  }

  @Override
  public boolean existsSettledOrderForCustomerAndStore(String customerId, UUID storeUid) {
    return orderRepository.existsSettledOrderForCustomerAndStore(customerId, storeUid);
  }

  @Override
  public List<UUID> findSettledStoreUidsByCustomerId(String customerId) {
    return orderRepository.findSettledStoreUidsByCustomerId(customerId);
  }

  @Override
  public List<Order> findSettledOrdersByStoreUid(UUID storeUid) {
    return mapper.toDomainList(orderRepository.findSettledOrdersByStoreUid(storeUid));
  }

  @Override
  public Map<String, Instant> findLastPurchaseByCustomerBetween(
      Instant fromInstant, Instant toExclusive) {
    Map<String, Instant> result = new LinkedHashMap<>();
    for (Object[] row :
        orderRepository.findLastPurchaseByCustomerBetween(fromInstant, toExclusive)) {
      if (row != null && row.length >= 2 && row[0] != null && row[1] != null) {
        result.put((String) row[0], (Instant) row[1]);
      }
    }
    return result;
  }

  @Override
  public List<Order> findOrdersCreatedBetween(Instant fromInstant, Instant toExclusive) {
    return mapper.toDomainList(orderRepository.findOrdersCreatedBetween(fromInstant, toExclusive));
  }
}
