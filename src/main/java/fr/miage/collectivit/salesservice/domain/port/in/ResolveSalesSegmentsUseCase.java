package fr.miage.collectivit.salesservice.domain.port.in;

import java.util.List;
import java.util.UUID;

/** Inbound use case for resolving customer audience segments from Sales data (SLE-345). */
public interface ResolveSalesSegmentsUseCase {

  List<String> getStoreCustomerIds(UUID storeUid);

  List<String> getActiveUserIdsSinceDays(int days);

  List<String> getUserIdsWithPurchaseCountBetween(int days, int minCount, int maxCount);
}
