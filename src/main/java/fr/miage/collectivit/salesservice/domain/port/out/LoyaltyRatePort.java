package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.MerchantLoyaltyRate;
import java.util.UUID;

public interface LoyaltyRatePort {

  MerchantLoyaltyRate getStoreLoyaltyRate(UUID storeUid);

  boolean isUserVfp(String userId);

  boolean isUserVfp(String userId, String callerBearerToken);
}
