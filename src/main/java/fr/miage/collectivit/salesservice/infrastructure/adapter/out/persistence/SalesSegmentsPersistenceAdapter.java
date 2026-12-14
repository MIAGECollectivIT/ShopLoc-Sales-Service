package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.port.out.SalesSegmentsPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderRepository;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.PaymentTransactionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SalesSegmentsPersistenceAdapter implements SalesSegmentsPersistencePort {

  private final OrderRepository orderRepository;
  private final PaymentTransactionRepository paymentTransactionRepository;

  @Override
  @Transactional(readOnly = true)
  public List<String> findDistinctCustomerIdsByStoreUid(UUID storeUid) {
    return orderRepository.findDistinctCustomerIdsByStoreUid(storeUid);
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> findDistinctActiveCustomerIdsSince(Instant since) {
    return orderRepository.findDistinctActiveCustomerIdsSince(since);
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> findDistinctApprovedUserIdsSince(Instant since) {
    return paymentTransactionRepository.findDistinctApprovedUserIdsSince(since);
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> findUserIdsWithApprovedTransactionCountBetween(
      Instant since, long minCount, long maxCount) {
    return paymentTransactionRepository.findUserIdsWithApprovedTransactionCountBetween(
        since, minCount, maxCount);
  }
}
