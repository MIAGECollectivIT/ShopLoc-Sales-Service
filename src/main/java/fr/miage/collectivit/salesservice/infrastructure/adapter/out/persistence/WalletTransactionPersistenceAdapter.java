package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.PagePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.WalletPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.WalletRepository;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.WalletTransactionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WalletTransactionPersistenceAdapter implements WalletTransactionPersistencePort {

  private final WalletTransactionRepository repository;
  private final WalletRepository walletRepository;
  private final WalletPersistenceMapper mapper;

  @Override
  public WalletTransaction save(WalletTransaction transaction) {
    fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
        walletEntity = resolveWalletEntity(transaction.getWallet());
    return mapper.toDomainTransaction(
        repository.save(mapper.toEntityTransaction(transaction, walletEntity)));
  }

  private fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
      resolveWalletEntity(fr.miage.collectivit.salesservice.domain.model.Wallet wallet) {
    if (wallet == null) {
      return null;
    }
    if (wallet.getId() != null) {
      return walletRepository.findById(wallet.getId()).orElseGet(() -> mapper.toEntity(wallet));
    }
    return mapper.toEntity(wallet);
  }

  @Override
  public List<WalletTransaction> findByUserIdOrderByCreatedAtDesc(String userId) {
    return repository.findByUserIdOrderByCreatedAtDesc(userId).stream()
        .map(mapper::toDomainTransaction)
        .toList();
  }

  @Override
  public DomainPage<WalletTransaction> findByUserIdOrderByCreatedAtDesc(
      String userId, DomainPageRequest pageRequest) {
    return PagePersistenceMapper.toDomainPage(
        repository.findByUserIdOrderByCreatedAtDesc(
            userId, PagePersistenceMapper.toPageable(pageRequest)),
        mapper::toDomainTransaction);
  }

  @Override
  public Optional<WalletTransaction> findByTransactionReference(String transactionReference) {
    return repository
        .findByTransactionReference(transactionReference)
        .map(mapper::toDomainTransaction);
  }

  @Override
  public Optional<WalletTransaction> findByUserIdAndIdempotencyKey(
      String userId, String idempotencyKey) {
    return repository
        .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
        .map(mapper::toDomainTransaction);
  }

  @Override
  public BigDecimal sumAmountByUserIdAndTypeAndCreatedAtAfter(
      String userId, WalletTransactionType type, Instant since) {
    return repository.sumAmountByUserIdAndTypeAndCreatedAtAfter(userId, type, since);
  }

  @Override
  public BigDecimal sumAmountByOrderReferenceAndType(
      String orderReference, WalletTransactionType type) {
    return repository.sumAmountByOrderReferenceAndType(orderReference, type);
  }
}
