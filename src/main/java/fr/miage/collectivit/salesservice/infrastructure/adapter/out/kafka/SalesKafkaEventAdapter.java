package fr.miage.collectivit.salesservice.infrastructure.adapter.out.kafka;

import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.OrderGiftItemBreakdown;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.OrderPaidKafkaEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.PhysicalPaymentCompletedEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event.StoreOrderBreakdown;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.event.OrderPaymentEventPublisher;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.event.PhysicalPaymentEventPublisher;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.event.TransactionApprovedKafkaEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.event.TransactionEventPublisher;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
@SuppressWarnings("PMD.LawOfDemeter")
public class SalesKafkaEventAdapter implements OrderEventPublisherPort {

  private final OrderPaymentEventPublisher orderPaymentEventPublisher;
  private final PhysicalPaymentEventPublisher physicalPaymentEventPublisher;
  private final TransactionEventPublisher transactionEventPublisher;

  @Override
  public void publishOrderPaid(OrderPaidMessage message) {
    List<StoreOrderBreakdown> stores =
        message.stores() == null
            ? List.of()
            : message.stores().stream()
                .map(s -> new StoreOrderBreakdown(s.storeUid(), s.storeName(), s.amount()))
                .toList();
    List<OrderGiftItemBreakdown> gifts =
        message.gifts() == null
            ? List.of()
            : message.gifts().stream()
                .map(
                    g ->
                        new OrderGiftItemBreakdown(
                            g.storeUid(), g.giftUid(), g.giftName(), g.quantity(), g.pointsCost()))
                .toList();
    OrderPaidKafkaEvent event =
        new OrderPaidKafkaEvent(
            message.orderReference(),
            message.customerId(),
            message.clientCode(),
            message.totalAmount(),
            message.currency(),
            stores,
            message.timestamp(),
            message.totalPointsCost(),
            gifts);
    runAfterCommit(() -> orderPaymentEventPublisher.publishOrderPaid(event));
  }

  @Override
  public void publishPhysicalPaymentCompleted(PhysicalPaymentMessage message) {
    PhysicalPaymentCompletedEvent event =
        new PhysicalPaymentCompletedEvent(
            message.transactionReference(),
            message.storeUid(),
            message.clientCode(),
            message.customerId(),
            message.amount(),
            message.currency(),
            message.timestamp());
    runAfterCommit(() -> physicalPaymentEventPublisher.publishPhysicalPaymentCompleted(event));
  }

  @Override
  public void publishTransactionApproved(TransactionApprovedMessage message) {
    TransactionApprovedKafkaEvent event =
        new TransactionApprovedKafkaEvent(
            message.userId(),
            message.transactionId(),
            message.reference(),
            message.amount(),
            message.currency(),
            message.timestamp());
    runAfterCommit(() -> transactionEventPublisher.publishTransactionApproved(event));
  }

  private static void runAfterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()
        && TransactionSynchronizationManager.isActualTransactionActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              action.run();
            }
          });
    } else {
      action.run();
    }
  }
}
