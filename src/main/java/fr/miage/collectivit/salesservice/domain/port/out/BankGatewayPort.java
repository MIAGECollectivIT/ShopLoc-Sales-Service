package fr.miage.collectivit.salesservice.domain.port.out;

import java.math.BigDecimal;

public interface BankGatewayPort {

  BankAuthResult authorize(BankAuthCommand command);

  record BankAuthCommand(
      BigDecimal amount, String currency, String reference, String paymentToken) {}

  record BankAuthResult(
      String status,
      String authorizationCode,
      String transactionId,
      BigDecimal amount,
      String currency,
      String reference,
      String timestamp,
      String rule) {}
}
