package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.PaymentTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

  Optional<PaymentTransaction> findFirstByReferenceOrderByCreatedAtDesc(String reference);

  List<PaymentTransaction> findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
      String userId, String status, Instant from, Instant to);

  Page<PaymentTransaction> findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
      String userId, String status, Instant from, Instant to, Pageable pageable);

  @Query(
      "SELECT COALESCE(SUM(p.amount), 0) FROM PaymentTransaction p "
          + "WHERE p.reference IN :references AND p.status = 'TRANSACTION_APPROVED'")
  BigDecimal sumApprovedAmountByReferences(@Param("references") Collection<String> references);

  @Query(
      "SELECT DISTINCT p.userId FROM PaymentTransaction p "
          + "WHERE p.createdAt >= :since AND p.status = 'TRANSACTION_APPROVED'")
  List<String> findDistinctApprovedUserIdsSince(@Param("since") Instant since);

  @Query(
      "SELECT p.userId FROM PaymentTransaction p "
          + "WHERE p.createdAt >= :since AND p.status = 'TRANSACTION_APPROVED' "
          + "GROUP BY p.userId "
          + "HAVING COUNT(p) BETWEEN :minCount AND :maxCount")
  List<String> findUserIdsWithApprovedTransactionCountBetween(
      @Param("since") Instant since,
      @Param("minCount") long minCount,
      @Param("maxCount") long maxCount);
}
