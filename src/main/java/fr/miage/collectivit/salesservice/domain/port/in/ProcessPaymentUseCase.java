package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import java.time.Instant;
import java.util.List;

/** Inbound port (Use Case) for payment authorization and transaction consultation. */
public interface ProcessPaymentUseCase {

  String getUserIdByReference(String reference);

  PaymentTransaction findPaymentByReference(String reference);

  List<PaymentTransaction> findUserApprovedPayments(String userId, Instant from, Instant to);

  DomainPage<PaymentTransaction> findUserApprovedPayments(
      String userId, Instant from, Instant to, DomainPageRequest pageRequest);
}
