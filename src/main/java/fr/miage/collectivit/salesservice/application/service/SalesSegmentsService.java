package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderRepository;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.PaymentTransactionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves customer audience segments from Sales persistence (orders & approved payment
 * transactions) for inter-service promotional campaign targeting (SLE-345).
 */
@Service
@RequiredArgsConstructor
public class SalesSegmentsService {

  private final OrderRepository orderRepository;
  private final PaymentTransactionRepository paymentTransactionRepository;

  @Transactional(readOnly = true)
  public List<String> getStoreCustomerIds(UUID storeUid) {
    if (storeUid == null) {
      return List.of();
    }
    return orderRepository.findDistinctCustomerIdsByStoreUid(storeUid);
  }

  @Transactional(readOnly = true)
  public List<String> getActiveUserIdsSinceDays(int days) {
    int safeDays = Math.min(365, Math.max(1, days));
    Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);
    Set<String> activeUsers = new LinkedHashSet<>();
    activeUsers.addAll(orderRepository.findDistinctActiveCustomerIdsSince(since));
    activeUsers.addAll(paymentTransactionRepository.findDistinctApprovedUserIdsSince(since));
    return List.copyOf(activeUsers);
  }

  @Transactional(readOnly = true)
  public List<String> getUserIdsWithPurchaseCountBetween(int days, int minCount, int maxCount) {
    int safeDays = Math.min(365, Math.max(1, days));
    long safeMin = Math.max(1, minCount);
    long safeMax = Math.max(safeMin, maxCount);
    Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);
    return paymentTransactionRepository.findUserIdsWithApprovedTransactionCountBetween(
        since, safeMin, safeMax);
  }
}
