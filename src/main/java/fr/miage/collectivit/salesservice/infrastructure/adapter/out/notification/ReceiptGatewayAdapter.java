package fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderDetails;
import fr.miage.collectivit.salesservice.domain.port.out.ReceiptGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReceiptGatewayAdapter implements ReceiptGatewayPort {

  private final ReceiptPdfService receiptPdfService;
  private final ObjectProvider<ReceiptEmailService> receiptEmailServiceProvider;

  @Override
  public byte[] generateReceiptPdf(OrderDetails order) {
    return receiptPdfService.generateReceiptPdf(OrderResponse.fromDomain(order));
  }

  @Override
  public boolean resendReceiptEmail(String orderIdentifier) {
    return receiptEmailServiceProvider.getObject().resendReceiptEmail(orderIdentifier);
  }
}
