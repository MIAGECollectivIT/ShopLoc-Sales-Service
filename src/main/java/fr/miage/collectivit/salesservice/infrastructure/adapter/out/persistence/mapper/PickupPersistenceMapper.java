package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.domain.model.OrderStorePickup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PickupPersistenceMapper {

  private final OrderPersistenceMapper orderMapper;

  public OrderStorePickup toDomainPickup(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .OrderStorePickup
          entity) {
    if (entity == null) {
      return null;
    }
    Order orderDomain = entity.getOrder() != null ? orderMapper.toDomain(entity.getOrder()) : null;
    return OrderStorePickup.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .order(orderDomain)
        .storeUid(entity.getStoreUid())
        .storeName(entity.getStoreName())
        .status(entity.getStatus())
        .pickupDeadline(entity.getPickupDeadline())
        .pickupCode(entity.getPickupCode())
        .validatedAt(entity.getValidatedAt())
        .pickedUpAt(entity.getPickedUpAt())
        .notifiedAt(entity.getNotifiedAt())
        .createdAt(entity.getCreatedAt())
        .updatedAt(entity.getUpdatedAt())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .OrderStorePickup
      toEntityPickup(
          OrderStorePickup domain,
          fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity.Order
              orderEntity) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
        .OrderStorePickup.builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .order(orderEntity)
        .storeUid(domain.getStoreUid())
        .storeName(domain.getStoreName())
        .status(domain.getStatus())
        .pickupDeadline(domain.getPickupDeadline())
        .pickupCode(domain.getPickupCode())
        .validatedAt(domain.getValidatedAt())
        .pickedUpAt(domain.getPickedUpAt())
        .notifiedAt(domain.getNotifiedAt())
        .createdAt(domain.getCreatedAt())
        .updatedAt(domain.getUpdatedAt())
        .build();
  }

  public OrderPickupNotification toDomainNotification(
      fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
              .OrderPickupNotification
          entity) {
    if (entity == null) {
      return null;
    }
    return OrderPickupNotification.builder()
        .id(entity.getId())
        .uid(entity.getUid())
        .customerId(entity.getCustomerId())
        .orderReference(entity.getOrderReference())
        .storeUid(entity.getStoreUid())
        .storeName(entity.getStoreName())
        .notificationType(entity.getNotificationType())
        .title(entity.getTitle())
        .message(entity.getMessage())
        .pickupDeadline(entity.getPickupDeadline())
        .readAt(entity.getReadAt())
        .createdAt(entity.getCreatedAt())
        .build();
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
          .OrderPickupNotification
      toEntityNotification(OrderPickupNotification domain) {
    if (domain == null) {
      return null;
    }
    return fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity
        .OrderPickupNotification.builder()
        .id(domain.getId())
        .uid(domain.getUid())
        .customerId(domain.getCustomerId())
        .orderReference(domain.getOrderReference())
        .storeUid(domain.getStoreUid())
        .storeName(domain.getStoreName())
        .notificationType(domain.getNotificationType())
        .title(domain.getTitle())
        .message(domain.getMessage())
        .pickupDeadline(domain.getPickupDeadline())
        .readAt(domain.getReadAt())
        .createdAt(domain.getCreatedAt())
        .build();
  }
}
