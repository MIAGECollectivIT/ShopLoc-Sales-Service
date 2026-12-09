package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.OrderPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PickupPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderRepository;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderStorePickupRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderStorePickupPersistenceAdapter implements OrderStorePickupPersistencePort {

  private final OrderStorePickupRepository pickupRepository;
  private final OrderRepository orderRepository;
  private final PickupPersistenceMapper mapper;
  private final OrderPersistenceMapper orderMapper;

  @Override
  public OrderStorePickup save(OrderStorePickup pickup) {
    fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
        orderEntity = resolveOrderEntity(pickup.getOrder());
    return mapper.toDomainPickup(pickupRepository.save(mapper.toEntityPickup(pickup, orderEntity)));
  }

  private fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
      resolveOrderEntity(fr.miage.collectivit.salesservice.domain.model.Order order) {
    if (order == null) {
      return null;
    }
    if (order.getId() != null) {
      return orderRepository.findById(order.getId()).orElseGet(() -> orderMapper.toEntity(order));
    }
    return orderMapper.toEntity(order);
  }

  @Override
  public Optional<OrderStorePickup> findByOrderIdAndStoreUid(Long orderId, UUID storeUid) {
    return pickupRepository.findByOrderIdAndStoreUid(orderId, storeUid).map(mapper::toDomainPickup);
  }

  @Override
  public List<OrderStorePickup> findByOrderId(Long orderId) {
    return pickupRepository.findByOrderId(orderId).stream().map(mapper::toDomainPickup).toList();
  }

  @Override
  public List<OrderStorePickup> findByOrderIdIn(Collection<Long> orderIds) {
    return pickupRepository.findByOrderIdIn(orderIds).stream().map(mapper::toDomainPickup).toList();
  }

  @Override
  public List<OrderStorePickup> findByOrderIdInAndStoreUid(
      Collection<Long> orderIds, UUID storeUid) {
    return pickupRepository.findByOrderIdInAndStoreUid(orderIds, storeUid).stream()
        .map(mapper::toDomainPickup)
        .toList();
  }

  @Override
  public Optional<OrderStorePickup> findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status) {
    return pickupRepository
        .findByStoreUidAndPickupCodeIgnoreCaseAndStatus(storeUid, pickupCode, status)
        .map(mapper::toDomainPickup);
  }

  @Override
  public boolean existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status) {
    return pickupRepository.existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
        storeUid, pickupCode, status);
  }
}
