package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.WalletPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.WalletRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WalletPersistenceAdapter implements WalletPersistencePort {

  private final WalletRepository repository;
  private final WalletPersistenceMapper mapper;

  @Override
  public Wallet save(Wallet wallet) {
    if (wallet.getId() != null) {
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
          existing = repository.findById(wallet.getId()).orElse(null);
      if (existing != null) {
        existing.setBalance(wallet.getBalance());
        existing.setCurrency(wallet.getCurrency());
        existing.setUpdatedAt(wallet.getUpdatedAt());
        return mapper.toDomain(repository.save(existing));
      }
    }
    return mapper.toDomain(repository.save(mapper.toEntity(wallet)));
  }

  @Override
  public Optional<Wallet> findByUserId(String userId) {
    return repository.findByUserId(userId).map(mapper::toDomain);
  }

  @Override
  public Optional<Wallet> findByUserIdForUpdate(String userId) {
    return repository.findByUserIdForUpdate(userId).map(mapper::toDomain);
  }

  @Override
  public List<Wallet> findAll() {
    return repository.findAll().stream().map(mapper::toDomain).toList();
  }
}
