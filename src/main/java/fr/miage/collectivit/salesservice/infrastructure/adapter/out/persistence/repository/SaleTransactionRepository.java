package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.SaleTransaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Generic repository querying across all sales transactions regardless of channel. */
@Repository
public interface SaleTransactionRepository extends JpaRepository<SaleTransaction, Long> {

  Optional<SaleTransaction> findByTransactionReference(String transactionReference);

  List<SaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid);

  List<SaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode);
}
