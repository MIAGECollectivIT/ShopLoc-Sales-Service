package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderPickupNotification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderPickupNotificationRepository
    extends JpaRepository<OrderPickupNotification, Long> {

  List<OrderPickupNotification> findTop30ByCustomerIdOrderByCreatedAtDesc(String customerId);

  Optional<OrderPickupNotification> findByUid(UUID uid);

  @Modifying
  @Query(
      "UPDATE OrderPickupNotification n SET n.readAt = :readAt "
          + "WHERE n.customerId = :customerId AND n.readAt IS NULL")
  int markAllAsReadByCustomerId(
      @Param("customerId") String customerId, @Param("readAt") Instant readAt);
}
