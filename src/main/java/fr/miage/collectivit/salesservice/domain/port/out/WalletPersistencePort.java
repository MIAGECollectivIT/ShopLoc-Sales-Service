package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.Wallet;
import java.util.Optional;

public interface WalletPersistencePort {

  Wallet save(Wallet wallet);

  Optional<Wallet> findByUserId(String userId);

  Optional<Wallet> findByUserIdForUpdate(String userId);
}
