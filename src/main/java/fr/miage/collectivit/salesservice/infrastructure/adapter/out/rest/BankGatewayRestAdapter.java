package fr.miage.collectivit.salesservice.infrastructure.adapter.out.rest;

import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PaymentAuthorizationRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PaymentAuthorizationResponse;
import fr.miage.collectivit.salesservice.infrastructure.client.BankGatewayClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BankGatewayRestAdapter implements BankGatewayPort {

  private final BankGatewayClient bankGatewayClient;

  @Override
  public BankAuthResult authorize(BankAuthCommand command) {
    PaymentAuthorizationResponse response =
        bankGatewayClient.authorize(
            new PaymentAuthorizationRequest(
                command.amount(), command.currency(), command.reference(), command.paymentToken()));
    if (response == null) {
      return null;
    }
    return new BankAuthResult(
        response.status(),
        response.authorizationCode(),
        response.transactionId(),
        response.amount(),
        response.currency(),
        response.reference(),
        response.timestamp(),
        response.rule());
  }
}
