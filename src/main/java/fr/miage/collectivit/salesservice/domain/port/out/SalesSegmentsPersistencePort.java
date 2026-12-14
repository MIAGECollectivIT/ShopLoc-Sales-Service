package fr.miage.collectivit.salesservice.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Outbound persistence port for resolving customer audience segments from Sales data. */
public interface SalesSegmentsPersistencePort {

  List<String> findDistinctCustomerIdsByStoreUid(UUID storeUid);

  List<String> findDistinctActiveCustomerIdsSince(Instant since);

  List<String> findDistinctApprovedUserIdsSince(Instant since);

  List<String> findUserIdsWithApprovedTransactionCountBetween(
      Instant since, long minCount, long maxCount);
}
