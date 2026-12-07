package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Inbound port (Use Case) for citizen digital wallet operations. */
public interface ManageWalletUseCase {

  BigDecimal getWeeklyReloadRemaining(String userId);

  WalletSnapshot getWallet(String userId);

  WalletSnapshot reload(String userId, ReloadWalletCommand command);

  WalletSnapshot debit(String userId, DebitWalletCommand command);

  List<WalletTransaction> findTransactionsByUser(String userId);

  DomainPage<WalletTransaction> findTransactionsByUser(
      String userId, DomainPageRequest pageRequest);

  Wallet findOrCreateWallet(String userId);

  record WalletSnapshot(Wallet wallet, BigDecimal weeklyReloadRemaining) {}

  record ReloadWalletCommand(BigDecimal amount, String paymentToken, String idempotencyKey) {}

  record DebitWalletCommand(
      BigDecimal amount,
      UUID storeUid,
      String storeName,
      String orderReference,
      String description) {}
}
