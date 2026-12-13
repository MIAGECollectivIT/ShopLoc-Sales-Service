package fr.miage.collectivit.salesservice.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderRepository;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.PaymentTransactionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SalesSegmentsServiceTest {

  @Mock private OrderRepository orderRepository;
  @Mock private PaymentTransactionRepository paymentTransactionRepository;

  @InjectMocks private SalesSegmentsService salesSegmentsService;

  @Test
  void shouldReturnDistinctCustomersForStore() {
    UUID storeUid = UUID.randomUUID();
    when(orderRepository.findDistinctCustomerIdsByStoreUid(storeUid))
        .thenReturn(List.of("user-1", "user-2"));

    List<String> result = salesSegmentsService.getStoreCustomerIds(storeUid);

    assertThat(result).containsExactly("user-1", "user-2");
  }

  @Test
  void shouldReturnActiveUsersSinceCutoffByCombiningOrdersAndPayments() {
    when(orderRepository.findDistinctActiveCustomerIdsSince(any(Instant.class)))
        .thenReturn(List.of("user-1", "user-2"));
    when(paymentTransactionRepository.findDistinctApprovedUserIdsSince(any(Instant.class)))
        .thenReturn(List.of("user-2", "user-3"));

    List<String> result = salesSegmentsService.getActiveUserIdsSinceDays(30);

    assertThat(result).containsExactlyInAnyOrder("user-1", "user-2", "user-3");
  }

  @Test
  void shouldReturnUsersWithPurchaseCountInRange() {
    when(paymentTransactionRepository.findUserIdsWithApprovedTransactionCountBetween(
            any(Instant.class), eq(3L), eq(4L)))
        .thenReturn(List.of("user-near-1", "user-near-2"));

    List<String> result = salesSegmentsService.getUserIdsWithPurchaseCountBetween(15, 3, 4);

    assertThat(result).containsExactly("user-near-1", "user-near-2");
  }
}
