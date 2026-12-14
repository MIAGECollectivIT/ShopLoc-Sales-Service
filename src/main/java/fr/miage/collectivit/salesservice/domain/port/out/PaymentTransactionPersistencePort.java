package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionPersistencePort {

  PaymentTransaction save(PaymentTransaction transaction);

  Optional<PaymentTransaction> findFirstByReferenceOrderByCreatedAtDesc(String reference);

  List<PaymentTransaction> findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
      String userId, String status, Instant from, Instant to);

  DomainPage<PaymentTransaction> findByUserIdAndStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
      String userId, String status, Instant from, Instant to, DomainPageRequest pageRequest);

  BigDecimal sumApprovedAmountByReferences(Collection<String> references);
}
