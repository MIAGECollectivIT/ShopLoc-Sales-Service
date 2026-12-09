package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderStorePickup;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderStorePickupRepository extends JpaRepository<OrderStorePickup, Long> {

  Optional<OrderStorePickup> findByOrderIdAndStoreUid(Long orderId, UUID storeUid);

  List<OrderStorePickup> findByOrderId(Long orderId);

  List<OrderStorePickup> findByOrderIdIn(Collection<Long> orderIds);

  List<OrderStorePickup> findByOrderIdInAndStoreUid(Collection<Long> orderIds, UUID storeUid);

  Optional<OrderStorePickup> findByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status);

  boolean existsByStoreUidAndPickupCodeIgnoreCaseAndStatus(
      UUID storeUid, String pickupCode, StorePickupStatus status);
}
