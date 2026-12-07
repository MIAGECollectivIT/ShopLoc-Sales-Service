package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.OrderPaidMessage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ApplicationEventPublisherPort {

  void publishOrderPaid(String orderIdentifier, OrderPaidMessage kafkaMessage);

  void publishOrderReadyForPickup(OrderReadyNotification notification);

  @SuppressWarnings("PMD.ExcessiveParameterList")
  record OrderReadyNotification(
      String orderReference,
      String customerId,
      String customerEmail,
      String clientCode,
      UUID storeUid,
      String storeName,
      Instant pickupDeadline,
      BigDecimal storeSubtotal,
      List<ReadyItem> items,
      boolean deadlineUpdated) {}

  record ReadyItem(
      UUID uid,
      UUID storeUid,
      String storeName,
      UUID productUid,
      String productName,
      BigDecimal unitPrice,
      Integer quantity,
      BigDecimal totalPrice,
      OrderItemType itemType,
      Integer pointsCost) {}
}
