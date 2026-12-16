package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import fr.miage.collectivit.salesservice.domain.port.out.PhysicalSaleTransactionPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.SalePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.PhysicalSaleTransactionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PhysicalSaleTransactionPersistenceAdapter
    implements PhysicalSaleTransactionPersistencePort {

  private final PhysicalSaleTransactionRepository repository;
  private final SalePersistenceMapper mapper;

  @Override
  public PhysicalSaleTransaction save(PhysicalSaleTransaction transaction) {
    return mapper.toDomainPhysical(repository.save(mapper.toEntityPhysical(transaction)));
  }

  @Override
  public Optional<PhysicalSaleTransaction> findByTransactionReference(String transactionReference) {
    return repository
        .findByTransactionReference(transactionReference)
        .map(mapper::toDomainPhysical);
  }

  @Override
  public List<PhysicalSaleTransaction> findByStoreUidOrderByCreatedAtDesc(UUID storeUid) {
    return repository.findByStoreUidOrderByCreatedAtDesc(storeUid).stream()
        .map(mapper::toDomainPhysical)
        .toList();
  }

  @Override
  public List<PhysicalSaleTransaction> findByClientCodeOrderByCreatedAtDesc(String clientCode) {
    return repository.findByClientCodeOrderByCreatedAtDesc(clientCode).stream()
        .map(mapper::toDomainPhysical)
        .toList();
  }

  @Override
  public List<PhysicalSaleTransaction> findByCreatedAtBetween(
      Instant fromInstant, Instant toExclusive) {
    return repository.findByCreatedAtBetween(fromInstant, toExclusive).stream()
        .map(mapper::toDomainPhysical)
        .toList();
  }
}
