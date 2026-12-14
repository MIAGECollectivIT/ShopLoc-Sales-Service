package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OrderPersistenceMapper {

  public Order toDomain(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
          entity) {
    if (entity == null) {
      return null;
    }
    Order domain =
        Order.builder()
            .id(entity.getId())
            .uid(entity.getUid())
            .orderReference(entity.getOrderReference())
            .customerId(entity.getCustomerId())
            .customerEmail(entity.getCustomerEmail())
            .clientCode(entity.getClientCode())
            .totalAmount(entity.getTotalAmount())
            .discountAmount(entity.getDiscountAmount())
            .appliedOffersJson(entity.getAppliedOffersJson())
            .totalPointsCost(entity.getTotalPointsCost())
            .currency(entity.getCurrency())
            .status(entity.getStatus())
            .expiresAt(entity.getExpiresAt())
            .createdAt(entity.getCreatedAt())
            .updatedAt(entity.getUpdatedAt())
            .receiptSentAt(entity.getReceiptSentAt())
            .items(new ArrayList<>())
            .build();
    if (entity.getItems() != null) {
      for (fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderItem
          itemEntity : entity.getItems()) {
        domain.addItem(toDomainItem(itemEntity));
      }
    }
    return domain;
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
      toEntity(Order domain) {
    if (domain == null) {
      return null;
    }
    fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order entity =
        fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
            .builder()
            .id(domain.getId())
            .uid(domain.getUid())
            .orderReference(domain.getOrderReference())
            .customerId(domain.getCustomerId())
            .customerEmail(domain.getCustomerEmail())
            .clientCode(domain.getClientCode())
            .totalAmount(domain.getTotalAmount())
            .discountAmount(domain.getDiscountAmount())
            .appliedOffersJson(domain.getAppliedOffersJson())
            .totalPointsCost(domain.getTotalPointsCost())
            .currency(domain.getCurrency())
            .status(domain.getStatus())
            .expiresAt(domain.getExpiresAt())
            .createdAt(domain.getCreatedAt())
            .updatedAt(domain.getUpdatedAt())
            .receiptSentAt(domain.getReceiptSentAt())
            .items(new ArrayList<>())
            .build();
    if (domain.getItems() != null) {
      for (OrderItem itemDomain : domain.getItems()) {
        entity.addItem(toEntityItem(itemDomain));
      }
    }
    return entity;
  }

  public OrderItem toDomainItem(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderItem
          entity) {
    if (entity == null) {
      return null;
    }
    return OrderItem.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .storeUid(entity.getStoreUid())
        .storeName(entity.getStoreName())
        .productUid(entity.getProductUid())
        .productName(entity.getProductName())
        .unitPrice(entity.getUnitPrice())
        .quantity(entity.getQuantity())
        .totalPrice(entity.getTotalPrice())
        .itemType(entity.getItemType())
        .pointsCost(entity.getPointsCost())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderItem
      toEntityItem(OrderItem domain) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.OrderItem
        .builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .storeUid(domain.getStoreUid())
        .storeName(domain.getStoreName())
        .productUid(domain.getProductUid())
        .productName(domain.getProductName())
        .unitPrice(domain.getUnitPrice())
        .quantity(domain.getQuantity())
        .totalPrice(domain.getTotalPrice())
        .itemType(domain.getItemType())
        .pointsCost(domain.getPointsCost())
        .build();
  }

  public List<Order> toDomainList(
      List<fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order>
          entities) {
    return entities.stream().map(this::toDomain).toList();
  }
}
