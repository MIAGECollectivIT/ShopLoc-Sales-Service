package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import org.springframework.stereotype.Component;

@Component
public class WalletPersistenceMapper {

  public Wallet toDomain(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
          entity) {
    if (entity == null) {
      return null;
    }
    return Wallet.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .userId(entity.getUserId())
        .balance(entity.getBalance())
        .currency(entity.getCurrency())
        .createdAt(entity.getCreatedAt())
        .updatedAt(entity.getUpdatedAt())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
      toEntity(Wallet domain) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
        .builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .userId(domain.getUserId())
        .balance(domain.getBalance())
        .currency(domain.getCurrency())
        .createdAt(domain.getCreatedAt())
        .updatedAt(domain.getUpdatedAt())
        .build();
  }

  public WalletTransaction toDomainTransaction(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .WalletTransaction
          entity) {
    if (entity == null) {
      return null;
    }
    return WalletTransaction.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .wallet(entity.getWallet() != null ? toDomain(entity.getWallet()) : null)
        .userId(entity.getUserId())
        .transactionReference(entity.getTransactionReference())
        .amount(entity.getAmount())
        .type(entity.getType())
        .status(entity.getStatus())
        .paymentReference(entity.getPaymentReference())
        .idempotencyKey(entity.getIdempotencyKey())
        .storeUid(entity.getStoreUid())
        .storeName(entity.getStoreName())
        .orderReference(entity.getOrderReference())
        .description(entity.getDescription())
        .balanceAfter(entity.getBalanceAfter())
        .createdAt(entity.getCreatedAt())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .WalletTransaction
      toEntityTransaction(
          WalletTransaction domain,
          fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Wallet
              walletEntity) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
        .WalletTransaction.builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .wallet(walletEntity)
        .userId(domain.getUserId())
        .transactionReference(domain.getTransactionReference())
        .amount(domain.getAmount())
        .type(domain.getType())
        .status(domain.getStatus())
        .paymentReference(domain.getPaymentReference())
        .idempotencyKey(domain.getIdempotencyKey())
        .storeUid(domain.getStoreUid())
        .storeName(domain.getStoreName())
        .orderReference(domain.getOrderReference())
        .description(domain.getDescription())
        .balanceAfter(domain.getBalanceAfter())
        .createdAt(domain.getCreatedAt())
        .build();
  }
}
