package fr.miage.collectivit.salesservice.infrastructure.adapter.out.event;

import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.OrderPaidMessage;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.event.OrderPaidEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.event.OrderReadyForPickupEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderItemResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.OrderGiftItemBreakdown;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.OrderPaidKafkaEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.StoreOrderBreakdown;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@SuppressWarnings("PMD.LawOfDemeter")
public class SpringApplicationEventAdapter implements ApplicationEventPublisherPort {

  private final ApplicationEventPublisher eventPublisher;

  @Override
  public void publishOrderPaid(String orderIdentifier, OrderPaidMessage kafkaMessage) {
    OrderPaidKafkaEvent kafkaEvent = null;
    if (kafkaMessage != null) {
      List<StoreOrderBreakdown> stores =
          kafkaMessage.stores() == null
              ? List.of()
              : kafkaMessage.stores().stream()
                  .map(s -> new StoreOrderBreakdown(s.storeUid(), s.storeName(), s.amount()))
                  .toList();
      List<OrderGiftItemBreakdown> gifts =
          kafkaMessage.gifts() == null
              ? List.of()
              : kafkaMessage.gifts().stream()
                  .map(
                      g ->
                          new OrderGiftItemBreakdown(
                              g.storeUid(),
                              g.giftUid(),
                              g.giftName(),
                              g.quantity(),
                              g.pointsCost()))
                  .toList();
      kafkaEvent =
          new OrderPaidKafkaEvent(
              kafkaMessage.orderReference(),
              kafkaMessage.customerId(),
              kafkaMessage.clientCode(),
              kafkaMessage.totalAmount(),
              kafkaMessage.currency(),
              stores,
              kafkaMessage.timestamp(),
              kafkaMessage.totalPointsCost(),
              gifts);
    }
    eventPublisher.publishEvent(new OrderPaidEvent(orderIdentifier, kafkaEvent));
  }

  @Override
  public void publishOrderReadyForPickup(OrderReadyNotification notification) {
    List<OrderItemResponse> items =
        notification.items() == null
            ? List.of()
            : notification.items().stream()
                .map(
                    i ->
                        new OrderItemResponse(
                            i.uid(),
                            i.storeUid(),
                            i.storeName(),
                            i.productUid(),
                            i.productName(),
                            i.unitPrice(),
                            i.quantity(),
                            i.totalPrice(),
                            i.itemType(),
                            i.pointsCost()))
                .toList();
    eventPublisher.publishEvent(
        new OrderReadyForPickupEvent(
            notification.orderReference(),
            notification.customerId(),
            notification.customerEmail(),
            notification.clientCode(),
            notification.storeUid(),
            notification.storeName(),
            notification.pickupDeadline(),
            notification.storeSubtotal(),
            items,
            notification.deadlineUpdated()));
  }
}
