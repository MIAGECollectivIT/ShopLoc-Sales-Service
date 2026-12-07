package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.SaleTransaction;
import fr.miage.collectivit.salesservice.domain.port.out.SaleTransactionPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.SalePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.SaleTransactionRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SaleTransactionPersistenceAdapter implements SaleTransactionPersistencePort {

  private final SaleTransactionRepository repository;
  private final SalePersistenceMapper mapper;

  @Override
  public SaleTransaction save(SaleTransaction transaction) {
    return mapper.toDomain(repository.save(mapper.toEntity(transaction)));
  }

  @Override
  public Optional<SaleTransaction> findByTransactionReference(String transactionReference) {
    return repository.findByTransactionReference(transactionReference).map(mapper::toDomain);
  }

  @Override
  public List<SaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid) {
    return repository.findByStoreUidOrderByCreatedAtDesc(storeUid).stream()
        .map(mapper::toDomain)
        .toList();
  }

  @Override
  public List<SaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode) {
    return repository.findByClientCodeOrderByCreatedAtDesc(clientCode).stream()
        .map(mapper::toDomain)
        .toList();
  }
}
