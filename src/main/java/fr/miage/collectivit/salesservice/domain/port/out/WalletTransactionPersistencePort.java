package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WalletTransactionPersistencePort {

  WalletTransaction save(WalletTransaction transaction);

  List<WalletTransaction> findByUserIdOrderByCreatedAtDesc(String userId);

  DomainPage<WalletTransaction> findByUserIdOrderByCreatedAtDesc(
      String userId, DomainPageRequest pageRequest);

  Optional<WalletTransaction> findByTransactionReference(String transactionReference);

  Optional<WalletTransaction> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);

  BigDecimal sumAmountByUserIdAndTypeAndCreatedAtAfter(
      String userId, WalletTransactionType type, Instant since);

  BigDecimal sumAmountByOrderReferenceAndType(String orderReference, WalletTransactionType type);
}
