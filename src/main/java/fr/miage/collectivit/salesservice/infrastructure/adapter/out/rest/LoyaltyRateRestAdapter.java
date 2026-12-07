package fr.miage.collectivit.salesservice.infrastructure.adapter.out.rest;

import fr.miage.collectivit.salesservice.domain.model.MerchantLoyaltyRate;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyRatePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.MerchantLoyaltyRateDto;
import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyRateClient;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LoyaltyRateRestAdapter implements LoyaltyRatePort {

  private final LoyaltyRateClient loyaltyRateClient;

  @Override
  public MerchantLoyaltyRate getStoreLoyaltyRate(UUID storeUid) {
    MerchantLoyaltyRateDto dto = loyaltyRateClient.getStoreLoyaltyRate(storeUid);
    if (dto == null) {
      return null;
    }
    return new MerchantLoyaltyRate(
        dto.storeUid(), dto.euroAmount(), dto.pointsReward(), dto.isCustom());
  }

  @Override
  public boolean isUserVfp(String userId) {
    return loyaltyRateClient.isUserVfp(userId);
  }

  @Override
  public boolean isUserVfp(String userId, String callerBearerToken) {
    return loyaltyRateClient.isUserVfp(userId, callerBearerToken);
  }
}
