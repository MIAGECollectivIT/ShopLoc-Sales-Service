package fr.miage.collectivit.salesservice.infrastructure.adapter.out.rest;

import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldCommand;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult;
import fr.miage.collectivit.salesservice.domain.model.LoyaltyHoldResult.ReservedGiftItem;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyHoldPort;
import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyHoldClient;
import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyHoldClient.CreateHoldRequest;
import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyHoldClient.HoldItemRequest;
import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyHoldClient.HoldResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@SuppressWarnings("PMD.LawOfDemeter")
public class LoyaltyHoldRestAdapter implements LoyaltyHoldPort {

  private final LoyaltyHoldClient loyaltyHoldClient;

  @Override
  public LoyaltyHoldResult createHold(LoyaltyHoldCommand command) {
    List<HoldItemRequest> items =
        command.items().stream()
            .map(i -> new HoldItemRequest(i.storeUid(), i.giftUid(), i.quantity()))
            .toList();
    HoldResponse response =
        loyaltyHoldClient.createHold(
            new CreateHoldRequest(
                command.orderReference(), command.userId(), command.expiresAt(), items));
    if (response == null) {
      return null;
    }
    List<ReservedGiftItem> reservedItems =
        response.items() == null
            ? List.of()
            : response.items().stream()
                .map(
                    i ->
                        new ReservedGiftItem(
                            i.storeUid(),
                            i.giftUid(),
                            i.giftName(),
                            i.unitPointsCost(),
                            i.quantity()))
                .toList();
    return new LoyaltyHoldResult(
        response.uid(),
        response.orderReference(),
        response.userId(),
        response.totalPoints(),
        response.status(),
        response.expiresAt(),
        reservedItems);
  }

  @Override
  public void releaseHold(String orderReference) {
    loyaltyHoldClient.releaseHold(orderReference);
  }
}
