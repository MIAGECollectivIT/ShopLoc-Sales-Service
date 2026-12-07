package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import java.math.BigDecimal;
import java.util.List;

/** Inbound port (Use Case) for citizen digital wallet operations. */
public interface ManageWalletUseCase {

  BigDecimal getWeeklyReloadRemaining(String userId);

  List<WalletTransaction> findTransactionsByUser(String userId);

  DomainPage<WalletTransaction> findTransactionsByUser(
      String userId, DomainPageRequest pageRequest);

  Wallet findOrCreateWallet(String userId);
}
