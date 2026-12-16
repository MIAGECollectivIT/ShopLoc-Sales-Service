package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.PhysicalSaleTransaction;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PhysicalSaleTransactionRepository
    extends JpaRepository<PhysicalSaleTransaction, Long> {

  Optional<PhysicalSaleTransaction> findByTransactionReference(String transactionReference);

  List<PhysicalSaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid);

  List<PhysicalSaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode);

  @EntityGraph(attributePaths = "items")
  @Query(
      "SELECT DISTINCT p FROM PhysicalSaleTransaction p "
          + "WHERE p.createdAt >= :fromInstant AND p.createdAt < :toExclusive "
          + "ORDER BY p.createdAt ASC")
  List<PhysicalSaleTransaction> findByCreatedAtBetween(
      @Param("fromInstant") Instant fromInstant, @Param("toExclusive") Instant toExclusive);
}
