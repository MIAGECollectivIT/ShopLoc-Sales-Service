package fr.miage.collectivit.salesservice.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import fr.miage.collectivit.salesservice.domain.exception.StoreServiceUnavailableException;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.OptimizeItineraryRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.TransportMode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayName("StoreClient Unit Tests")
class StoreClientTest {

  private StoreClient storeClient;
  private MockRestServiceServer mockServer;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8089");
    mockServer = MockRestServiceServer.bindTo(builder).build();
    storeClient = new StoreClient(null, "http://localhost:8089");
    storeClient.setRestClient(builder.build());
  }

  @Test
  @DisplayName("getMerchantStoreUids should read 'uid' field strictly and ignore numeric 'id'")
  void shouldReadOnlyUidFromStoresMe() {
    UUID storeUid1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    UUID storeUid2 = UUID.fromString("22222222-2222-2222-2222-222222222222");

    mockServer
        .expect(requestTo("http://localhost:8089/v1/stores/me"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                """
                [
                  {"uid": "%s", "name": "Store 1"},
                  {"id": 99, "name": "Legacy without uid"},
                  {"uid": "%s", "id": 100, "name": "Store 2"}
                ]
                """
                    .formatted(storeUid1, storeUid2),
                MediaType.APPLICATION_JSON));

    Set<UUID> result = storeClient.getMerchantStoreUids("jwt-token");

    assertThat(result).containsExactlyInAnyOrder(storeUid1, storeUid2);
    mockServer.verify();
  }

  @Test
  @DisplayName("getProductPrice and updateStock should call UUID endpoints")
  void shouldCallUuidEndpointsForProductPriceAndStock() {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    UUID productUid = UUID.fromString("33333333-3333-3333-3333-333333333333");

    mockServer
        .expect(
            requestTo("http://localhost:8089/v1/stores/" + storeUid + "/products/" + productUid))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess("{\"price\": 4.50}", MediaType.APPLICATION_JSON));

    mockServer
        .expect(
            requestTo(
                "http://localhost:8089/v1/stores/"
                    + storeUid
                    + "/products/"
                    + productUid
                    + "/stock"))
        .andExpect(method(HttpMethod.PATCH))
        .andRespond(withSuccess());

    Optional<BigDecimal> price = storeClient.getProductPrice(storeUid, productUid);
    assertThat(price).isPresent();
    assertThat(price.get()).isEqualByComparingTo("4.50");

    storeClient.updateStock(storeUid, productUid, -2);
    mockServer.verify();
  }

  @Test
  @DisplayName("optimizeItinerary should throw IllegalArgumentException on HTTP 400")
  void shouldThrowIllegalArgumentOnOptimizeItineraryBadRequest() {
    mockServer
        .expect(requestTo("http://localhost:8089/v1/stores/itinerary/optimize"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withBadRequest().body("{\"detail\":\"Invalid request content.\"}"));

    OptimizeItineraryRequest req =
        new OptimizeItineraryRequest(List.of(), null, null, null, TransportMode.DRIVING, null);

    assertThatThrownBy(() -> storeClient.optimizeItinerary(req))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("invalide");
    mockServer.verify();
  }

  @Test
  @DisplayName("optimizeItinerary should throw StoreServiceUnavailableException on HTTP 503")
  void shouldThrowUnavailableOnOptimizeItineraryServiceUnavailable() {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    mockServer
        .expect(requestTo("http://localhost:8089/v1/stores/itinerary/optimize"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withServiceUnavailable());

    OptimizeItineraryRequest req =
        new OptimizeItineraryRequest(
            List.of(storeUid), null, null, null, TransportMode.DRIVING, null);

    assertThatThrownBy(() -> storeClient.optimizeItinerary(req))
        .isInstanceOf(StoreServiceUnavailableException.class);
    mockServer.verify();
  }
}
