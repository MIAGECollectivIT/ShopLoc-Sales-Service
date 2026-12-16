package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhysicalSaleTransactionPersistencePort {

  PhysicalSaleTransaction save(PhysicalSaleTransaction transaction);

  Optional<PhysicalSaleTransaction> findByTransactionReference(String transactionReference);

  List<PhysicalSaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid);

  List<PhysicalSaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode);

  List<PhysicalSaleTransaction> findByCreatedAtBetween(Instant fromInstant, Instant toExclusive);
}
