package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import org.springframework.stereotype.Component;

@Component
public class PaymentPersistenceMapper {

  public PaymentTransaction toDomain(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .PaymentTransaction
          entity) {
    if (entity == null) {
      return null;
    }
    return PaymentTransaction.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .transactionId(entity.getTransactionId())
        .reference(entity.getReference())
        .amount(entity.getAmount())
        .currency(entity.getCurrency())
        .status(entity.getStatus())
        .authorizationCode(entity.getAuthorizationCode())
        .paymentMethodToken(entity.getPaymentMethodToken())
        .userId(entity.getUserId())
        .createdAt(entity.getCreatedAt())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .PaymentTransaction
      toEntity(PaymentTransaction domain) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
        .PaymentTransaction.builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .transactionId(domain.getTransactionId())
        .reference(domain.getReference())
        .amount(domain.getAmount())
        .currency(domain.getCurrency())
        .status(domain.getStatus())
        .authorizationCode(domain.getAuthorizationCode())
        .paymentMethodToken(domain.getPaymentMethodToken())
        .userId(domain.getUserId())
        .createdAt(domain.getCreatedAt())
        .build();
  }
}
