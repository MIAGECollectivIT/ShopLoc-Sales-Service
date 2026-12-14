package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import fr.miage.collectivit.salesservice.domain.model.SaleTransaction;
import fr.miage.collectivit.salesservice.domain.model.SaleTransactionItem;
import java.util.ArrayList;
import org.springframework.stereotype.Component;

@Component
public class SalePersistenceMapper {

  public SaleTransaction toDomain(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .SaleTransaction
          entity) {
    if (entity == null) {
      return null;
    }
    SaleTransaction domain =
        SaleTransaction.builder()
            .id(entity.getId())
            .uid(entity.getUid())
            .transactionReference(entity.getTransactionReference())
            .storeUid(entity.getStoreUid())
            .clientCode(entity.getClientCode())
            .customerId(entity.getCustomerId())
            .amount(entity.getAmount())
            .currency(entity.getCurrency())
            .pointsEarned(entity.getPointsEarned())
            .pointsRateApplied(entity.getPointsRateApplied())
            .status(entity.getStatus())
            .createdAt(entity.getCreatedAt())
            .items(new ArrayList<>())
            .build();
    if (entity.getItems() != null) {
      for (fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .SaleTransactionItem
          item : entity.getItems()) {
        domain.addItem(toDomainItem(item));
      }
    }
    return domain;
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .SaleTransaction
      toEntity(SaleTransaction domain) {
    if (domain == null) {
      return null;
    }
    fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.SaleTransaction
        entity =
            fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
                .SaleTransaction.builder()
                .id(domain.getId())
                .uid(domain.getUid())
                .transactionReference(domain.getTransactionReference())
                .storeUid(domain.getStoreUid())
                .clientCode(domain.getClientCode())
                .customerId(domain.getCustomerId())
                .amount(domain.getAmount())
                .currency(domain.getCurrency())
                .pointsEarned(domain.getPointsEarned())
                .pointsRateApplied(domain.getPointsRateApplied())
                .status(domain.getStatus())
                .createdAt(domain.getCreatedAt())
                .items(new ArrayList<>())
                .build();
    if (domain.getItems() != null) {
      for (SaleTransactionItem item : domain.getItems()) {
        entity.addItem(toEntityItem(item));
      }
    }
    return entity;
  }

  public PhysicalSaleTransaction toDomainPhysical(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .PhysicalSaleTransaction
          entity) {
    if (entity == null) {
      return null;
    }
    PhysicalSaleTransaction domain =
        PhysicalSaleTransaction.builder()
            .id(entity.getId())
            .uid(entity.getUid())
            .transactionReference(entity.getTransactionReference())
            .storeUid(entity.getStoreUid())
            .clientCode(entity.getClientCode())
            .customerId(entity.getCustomerId())
            .amount(entity.getAmount())
            .currency(entity.getCurrency())
            .pointsEarned(entity.getPointsEarned())
            .pointsRateApplied(entity.getPointsRateApplied())
            .status(entity.getStatus())
            .createdAt(entity.getCreatedAt())
            .merchantId(entity.getMerchantId())
            .paymentMethod(entity.getPaymentMethod())
            .items(new ArrayList<>())
            .build();
    if (entity.getItems() != null) {
      for (fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .SaleTransactionItem
          item : entity.getItems()) {
        domain.addItem(toDomainItem(item));
      }
    }
    return domain;
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .PhysicalSaleTransaction
      toEntityPhysical(PhysicalSaleTransaction domain) {
    if (domain == null) {
      return null;
    }
    fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
            .PhysicalSaleTransaction
        entity =
            fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
                .PhysicalSaleTransaction.builder()
                .id(domain.getId())
                .uid(domain.getUid())
                .transactionReference(domain.getTransactionReference())
                .storeUid(domain.getStoreUid())
                .clientCode(domain.getClientCode())
                .customerId(domain.getCustomerId())
                .amount(domain.getAmount())
                .currency(domain.getCurrency())
                .pointsEarned(domain.getPointsEarned())
                .pointsRateApplied(domain.getPointsRateApplied())
                .status(domain.getStatus())
                .createdAt(domain.getCreatedAt())
                .merchantId(domain.getMerchantId())
                .paymentMethod(domain.getPaymentMethod())
                .items(new ArrayList<>())
                .build();
    if (domain.getItems() != null) {
      for (SaleTransactionItem item : domain.getItems()) {
        entity.addItem(toEntityItem(item));
      }
    }
    return entity;
  }

  public SaleTransactionItem toDomainItem(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .SaleTransactionItem
          entity) {
    if (entity == null) {
      return null;
    }
    return SaleTransactionItem.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .productUid(entity.getProductUid())
        .productName(entity.getProductName())
        .unitPrice(entity.getUnitPrice())
        .quantity(entity.getQuantity())
        .totalPrice(entity.getTotalPrice())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .SaleTransactionItem
      toEntityItem(SaleTransactionItem domain) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
        .SaleTransactionItem.builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .productUid(domain.getProductUid())
        .productName(domain.getProductName())
        .unitPrice(domain.getUnitPrice())
        .quantity(domain.getQuantity())
        .totalPrice(domain.getTotalPrice())
        .build();
  }
}
