package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.domain.port.in.ResolveSalesSegmentsUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class InternalSalesSegmentsControllerTest {

  @Mock private ResolveSalesSegmentsUseCase salesSegmentsService;

  @InjectMocks private InternalSalesSegmentsController controller;

  @Test
  void shouldReturnStoreCustomers() {
    UUID storeUid = UUID.randomUUID();
    when(salesSegmentsService.getStoreCustomerIds(storeUid)).thenReturn(List.of("u-1", "u-2"));

    ResponseEntity<List<String>> response = controller.getStoreCustomers(storeUid);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsExactly("u-1", "u-2");
  }

  @Test
  void shouldReturnActiveUsersSinceDays() {
    when(salesSegmentsService.getActiveUserIdsSinceDays(30)).thenReturn(List.of("u-1"));

    ResponseEntity<List<String>> response = controller.getActiveUsersSince(30);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsExactly("u-1");
  }

  @Test
  void shouldReturnUsersByPurchaseCountRange() {
    when(salesSegmentsService.getUserIdsWithPurchaseCountBetween(15, 3, 4))
        .thenReturn(List.of("u-near"));

    ResponseEntity<List<String>> response = controller.getUsersByPurchaseCount(15, 3, 4);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsExactly("u-near");
  }
}
