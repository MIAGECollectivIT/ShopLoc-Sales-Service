package fr.miage.collectivit.salesservice.infrastructure.adapter.in.event;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification.OrderReadyEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderReadyEventListener {

  private final OrderReadyEmailService orderReadyEmailService;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onOrderReadyForPickup(OrderReadyForPickupEvent event) {
    if (event == null) {
      return;
    }
    if (log.isInfoEnabled()) {
      log.info(
          "Dispatching pickup readiness notification email for order {} store {}",
          event.orderReference(),
          event.storeUid());
    }
    orderReadyEmailService.sendOrderReadyEmailAsync(event);
  }
}
