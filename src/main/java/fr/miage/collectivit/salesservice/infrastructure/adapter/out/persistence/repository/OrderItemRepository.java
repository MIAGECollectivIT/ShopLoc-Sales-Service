package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

  List<OrderItem> findByStoreUid(UUID storeUid);

  @Query(
      "SELECT oi.storeUid, oi.productUid, oi.productName, o.createdAt, oi.quantity, oi.totalPrice "
          + "FROM OrderItem oi JOIN oi.order o "
          + "WHERE oi.itemType = :itemType "
          + "AND o.status IN :statuses "
          + "AND o.createdAt >= :fromInstant AND o.createdAt < :toExclusive")
  List<Object[]> findAnonymizedProductSalesBetween(
      @Param("itemType") OrderItemType itemType,
      @Param("statuses") List<OrderStatus> statuses,
      @Param("fromInstant") Instant fromInstant,
      @Param("toExclusive") Instant toExclusive);
}
