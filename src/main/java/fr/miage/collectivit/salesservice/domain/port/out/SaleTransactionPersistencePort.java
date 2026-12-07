package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.SaleTransaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaleTransactionPersistencePort {

  SaleTransaction save(SaleTransaction transaction);

  Optional<SaleTransaction> findByTransactionReference(String transactionReference);

  List<SaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid);

  List<SaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode);
}
