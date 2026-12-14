package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderDetails;

/** Outbound port for generating official purchase receipts and dispatching receipt emails. */
public interface ReceiptGatewayPort {

  byte[] generateReceiptPdf(OrderDetails order);

  boolean resendReceiptEmail(String orderIdentifier);
}
