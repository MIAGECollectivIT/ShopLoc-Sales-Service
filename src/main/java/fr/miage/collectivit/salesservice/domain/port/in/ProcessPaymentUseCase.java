package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Inbound port (Use Case) for payment authorization and transaction consultation. */
public interface ProcessPaymentUseCase {

  PaymentTransaction authorizePayment(AuthorizePaymentCommand command, String userId);

  String getUserIdByReference(String reference);

  PaymentTransaction findPaymentByReference(String reference);

  List<PaymentTransaction> findUserApprovedPayments(String userId, Instant from, Instant to);

  DomainPage<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to, DomainPageRequest pageRequest);

  record AuthorizePaymentCommand(
      BigDecimal amount, String currency, String reference, String paymentToken) {}
}
