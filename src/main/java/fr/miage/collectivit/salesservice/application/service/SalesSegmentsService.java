package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.port.in.ResolveSalesSegmentsUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.SalesSegmentsPersistencePort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/**
 * Pure application service resolving customer audience segments from Sales persistence ports
 * (SLE-345).
 */
@RequiredArgsConstructor
public class SalesSegmentsService implements ResolveSalesSegmentsUseCase {

  private final SalesSegmentsPersistencePort segmentsPersistencePort;

  @Override
  public List<String> getStoreCustomerIds(UUID storeUid) {
    if (storeUid == null) {
      return List.of();
    }
    return segmentsPersistencePort.findDistinctCustomerIdsByStoreUid(storeUid);
  }

  @Override
  public List<String> getActiveUserIdsSinceDays(int days) {
    int safeDays = Math.min(365, Math.max(1, days));
    Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);
    Set<String> activeUsers = new LinkedHashSet<>();
    activeUsers.addAll(segmentsPersistencePort.findDistinctActiveCustomerIdsSince(since));
    activeUsers.addAll(segmentsPersistencePort.findDistinctApprovedUserIdsSince(since));
    return List.copyOf(activeUsers);
  }

  @Override
  public List<String> getUserIdsWithPurchaseCountBetween(int days, int minCount, int maxCount) {
    int safeDays = Math.min(365, Math.max(1, days));
    long safeMin = Math.max(1, minCount);
    long safeMax = Math.max(safeMin, maxCount);
    Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);
    return segmentsPersistencePort.findUserIdsWithApprovedTransactionCountBetween(
        since, safeMin, safeMax);
  }
}
