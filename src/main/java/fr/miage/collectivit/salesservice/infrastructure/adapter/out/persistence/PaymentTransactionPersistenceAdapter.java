package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PagePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PaymentPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.PaymentTransactionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentTransactionPersistenceAdapter implements PaymentTransactionPersistencePort {

  private final PaymentTransactionRepository repository;
  private final PaymentPersistenceMapper mapper;

  @Override
  public PaymentTransaction save(PaymentTransaction transaction) {
    return mapper.toDomain(repository.save(mapper.toEntity(transaction)));
  }

  @Override
  public Optional<PaymentTransaction> findFirstByReferenceOrderByCreatedAtDesc(String reference) {
    return repository.findFirstByReferenceOrderByCreatedAtDesc(reference).map(mapper::toDomain);
  }

  @Override
  public List<PaymentTransaction> findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
      String userId, String status, Instant from, Instant to) {
    return repository
        .findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(userId, status, from, to)
        .stream()
        .map(mapper::toDomain)
        .toList();
  }

  @Override
  public DomainPage<PaymentTransaction>
      findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
          String userId, String status, Instant from, Instant to, DomainPageRequest pageRequest) {
    return PagePersistenceMapper.toDomainPage(
        repository.findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            userId, status, from, to, PagePersistenceMapper.toPageable(pageRequest)),
        mapper::toDomain);
  }

  @Override
  public BigDecimal sumApprovedAmountByReferences(Collection<String> references) {
    return repository.sumApprovedAmountByReferences(references);
  }
}
