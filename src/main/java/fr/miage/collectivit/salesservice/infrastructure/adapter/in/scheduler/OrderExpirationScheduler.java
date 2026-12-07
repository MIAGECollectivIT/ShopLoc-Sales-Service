package fr.miage.collectivit.salesservice.infrastructure.adapter.in.scheduler;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderExpirationScheduler {

  private final ManageOrdersUseCase manageOrdersUseCase;

  @Scheduled(fixedDelay = 60_000L)
  public void expirePendingOrders() {
    manageOrdersUseCase.expirePendingOrders();
  }
}
