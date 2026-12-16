package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
@SuppressWarnings({"PMD.TooManyMethods", "PMD.AvoidDuplicateLiterals"})
public interface OrderRepository extends JpaRepository<Order, Long> {

  String GRAPH_ITEMS = "items";

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  Optional<Order> findByUid(UUID uid);

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  Optional<Order> findByOrderReference(String orderReference);

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId);

  @Override
  @EntityGraph(attributePaths = GRAPH_ITEMS)
  List<Order> findAll();

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  List<Order> findByStatusAndExpiresAtBefore(OrderStatus status, Instant expiresAt);

  Page<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId, Pageable pageable);

  @Query(
      "SELECT COUNT(o) > 0 FROM Order o JOIN o.items i "
          + "WHERE o.customerId = :customerId AND i.storeUid = :storeUid "
          + "AND o.status IN ('PAID', 'DELIVERED', 'COMPLETED')")
  boolean existsSettledOrderForCustomerAndStore(
      @Param("customerId") String customerId, @Param("storeUid") UUID storeUid);

  @Query(
      "SELECT DISTINCT i.storeUid FROM Order o JOIN o.items i "
          + "WHERE o.customerId = :customerId AND i.storeUid IS NOT NULL "
          + "AND o.status IN ('PAID', 'DELIVERED', 'COMPLETED')")
  List<UUID> findSettledStoreUidsByCustomerId(@Param("customerId") String customerId);

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  @Query(
      "SELECT DISTINCT o FROM Order o JOIN o.items i "
          + "WHERE i.storeUid = :storeUid "
          + "AND o.status IN ('PAID', 'COMPLETED') "
          + "ORDER BY o.createdAt DESC")
  List<Order> findSettledOrdersByStoreUid(@Param("storeUid") UUID storeUid);

  @Query(
      "SELECT DISTINCT o.customerId FROM Order o JOIN o.items i "
          + "WHERE i.storeUid = :storeUid "
          + "AND o.status IN ('PAID', 'DELIVERED', 'COMPLETED')")
  List<String> findDistinctCustomerIdsByStoreUid(@Param("storeUid") UUID storeUid);

  @Query(
      "SELECT DISTINCT o.customerId FROM Order o "
          + "WHERE o.createdAt >= :since "
          + "AND o.status IN ('PAID', 'DELIVERED', 'COMPLETED')")
  List<String> findDistinctActiveCustomerIdsSince(@Param("since") Instant since);

  @Query(
      "SELECT o.customerId, MAX(o.createdAt) FROM Order o "
          + "WHERE o.customerId IS NOT NULL "
          + "AND o.status IN ('PAID', 'DELIVERED', 'COMPLETED') "
          + "AND o.createdAt >= :fromInstant AND o.createdAt < :toExclusive "
          + "GROUP BY o.customerId")
  List<Object[]> findLastPurchaseByCustomerBetween(
      @Param("fromInstant") Instant fromInstant, @Param("toExclusive") Instant toExclusive);

  @EntityGraph(attributePaths = GRAPH_ITEMS)
  @Query(
      "SELECT DISTINCT o FROM Order o "
          + "WHERE o.createdAt >= :fromInstant AND o.createdAt < :toExclusive "
          + "ORDER BY o.createdAt ASC")
  List<Order> findOrdersCreatedBetween(
      @Param("fromInstant") Instant fromInstant, @Param("toExclusive") Instant toExclusive);
}
