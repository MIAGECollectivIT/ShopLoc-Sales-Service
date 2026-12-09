package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderStorePickupPersistencePort {

  OrderStorePickup save(OrderStorePickup pickup);

  Optional<OrderStorePickup> findByOrderIdAndStoreUid(Long orderId, UUID storeUid);

  List<OrderStorePickup> findByOrderId(Long orderId);

  List<OrderStorePickup> findByOrderIdIn(Collection<Long> orderIds);

  List<OrderStorePickup> findByOrderIdInAndStoreUid(Collection<Long> orderIds, UUID storeUid);

  Optional<OrderStorePickup> findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status);

  boolean existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status);
}
