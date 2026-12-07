package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldCommand;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult;

public interface LoyaltyHoldPort {

  LoyaltyHoldResult createHold(LoyaltyHoldCommand command);

  void releaseHold(String orderReference);
}
