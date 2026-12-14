package fr.miage.collectivit.salesservice.infrastructure.client;

import fr.miage.collectivit.salesservice.domain.exception.InsufficientStockException;
import fr.miage.collectivit.salesservice.domain.exception.StoreServiceUnavailableException;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.StoreOfferDto;
import fr.miage.collectivit.salesservice.infrastructure.security.ServiceTokenProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTTP REST client communicating with Store Service to reserve and release product stocks (Saga).
 */
@Slf4j
@Setter
@Component
@SuppressWarnings({"PMD.GodClass", "PMD.CouplingBetweenObjects"})
public class StoreClient {

  public static final String STOCK_UPDATE_PATH =
      "/v1/stores/{storeUid}/products/{productUid}/stock";
  private static final String BEARER_PREFIX = "Bearer ";

  private final ServiceTokenProvider serviceTokenProvider;
  private RestClient restClient;

  @Autowired
  public StoreClient(
      RestClient.Builder restClientBuilder,
      ServiceTokenProvider serviceTokenProvider,
      @Value("${services.store.url:http://store-service:8080}") String storeServiceUrl) {
    this.serviceTokenProvider = serviceTokenProvider;
    this.restClient = restClientBuilder.baseUrl(storeServiceUrl).build();
  }

  public StoreClient(ServiceTokenProvider serviceTokenProvider, String storeServiceUrl) {
    this.serviceTokenProvider = serviceTokenProvider;
    this.restClient =
        RestClient.builder()
            .baseUrl(storeServiceUrl)
            .requestFactory(createClientHttpRequestFactory())
            .build();
  }

  @SuppressWarnings("PMD.CloseResource")
  private static ClientHttpRequestFactory createClientHttpRequestFactory() {
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(Duration.ofSeconds(5));
    return factory;
  }

  public fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary
          .OptimizeItineraryResponse
      optimizeItinerary(
          fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary
                  .OptimizeItineraryRequest
              request) {
    try {
      var requestBuilder = restClient.post().uri("/v1/stores/itinerary/optimize").body(request);
      applyServiceAuth(requestBuilder);
      return requestBuilder
          .retrieve()
          .body(
              fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary
                  .OptimizeItineraryResponse.class);
    } catch (HttpClientErrorException.BadRequest ex) {
      if (log.isWarnEnabled()) {
        log.warn(
            "Invalid itinerary optimization request rejected by Store Service: {}",
            ex.getResponseBodyAsString());
      }
      throw new IllegalArgumentException(
          "Requête de calcul d'itinéraire invalide pour cette commande.", ex);
    } catch (RestClientException ex) {
      if (log.isErrorEnabled()) {
        log.error("Failed to call Store Service optimize itinerary: {}", ex.getMessage());
      }
      throw new StoreServiceUnavailableException(
          "Impossible de joindre le service des commerces pour le calcul d'itinéraire", ex);
    }
  }

  private void applyServiceAuth(RestClient.RequestHeadersSpec<?> requestBuilder) {
    String token =
        serviceTokenProvider != null ? serviceTokenProvider.generateServiceToken() : null;
    if (token != null && !token.isBlank()) {
      requestBuilder.header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + token);
    }
  }

  public void updateStock(UUID storeUid, UUID productUid, int quantityDelta) {
    try {
      executeStockPatch(storeUid, productUid, quantityDelta);
      if (log.isInfoEnabled()) {
        log.info(
            "Stock updated on Store Service: store={}, product={}, delta={}",
            storeUid,
            productUid,
            quantityDelta);
      }
    } catch (HttpClientErrorException.BadRequest ex) {
      handleBadRequest(storeUid, productUid, ex);
    } catch (RestClientException ex) {
      handleClientException(storeUid, productUid, ex);
    }
  }

  public Optional<java.math.BigDecimal> getProductPrice(UUID storeUid, UUID productUid) {
    try {
      var requestBuilder =
          restClient.get().uri("/v1/stores/{storeUid}/products/{productUid}", storeUid, productUid);
      applyServiceAuth(requestBuilder);
      Map<?, ?> response = requestBuilder.retrieve().body(Map.class);
      if (response != null && response.get("price") != null) {
        return Optional.of(new java.math.BigDecimal(response.get("price").toString()));
      }
      return Optional.empty();
    } catch (RestClientException ex) {
      if (log.isDebugEnabled()) {
        log.debug(
            "Could not fetch product price from Store Service for store {} product {}: {}",
            storeUid,
            productUid,
            ex.getMessage());
      }
      return Optional.empty();
    }
  }

  @SuppressWarnings("unchecked")
  public Set<UUID> getMerchantStoreUids(String rawBearerToken) {
    if (rawBearerToken == null || rawBearerToken.isBlank()) {
      return Set.of();
    }
    try {
      List<Map<String, Object>> stores =
          restClient
              .get()
              .uri("/v1/stores/me")
              .header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + rawBearerToken.trim())
              .retrieve()
              .body(List.class);
      if (stores == null || stores.isEmpty()) {
        return Set.of();
      }
      Set<UUID> storeUids = new HashSet<>();
      for (Map<String, Object> store : stores) {
        extractStoreUid(store).ifPresent(storeUids::add);
      }
      return storeUids;
    } catch (RestClientException ex) {
      if (log.isWarnEnabled()) {
        log.warn("Failed to fetch merchant store UIDs from Store Service: {}", ex.getMessage());
      }
      return Set.of();
    }
  }

  private Optional<UUID> extractStoreUid(Map<String, Object> store) {
    Object uidObj = store != null ? store.get("uid") : null;
    if (uidObj instanceof UUID uuid) {
      return Optional.of(uuid);
    }
    if (uidObj == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(UUID.fromString(uidObj.toString().trim()));
    } catch (IllegalArgumentException ignored) {
      return Optional.empty();
    }
  }

  private void executeStockPatch(UUID storeUid, UUID productUid, int quantityDelta) {
    var requestBuilder =
        restClient
            .patch()
            .uri(STOCK_UPDATE_PATH, storeUid, productUid)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("quantityDelta", quantityDelta));

    applyServiceAuth(requestBuilder);
    requestBuilder.retrieve().toBodilessEntity();
  }

  public Optional<String> getStoreAddress(UUID storeUid) {
    if (storeUid == null) {
      return Optional.empty();
    }
    try {
      var requestBuilder = restClient.get().uri("/v1/stores/{storeUid}", storeUid);
      applyServiceAuth(requestBuilder);
      Map<?, ?> response = requestBuilder.retrieve().body(Map.class);
      if (response != null && response.get("address") != null) {
        String addr = response.get("address").toString().trim();
        return addr.isEmpty() ? Optional.empty() : Optional.of(addr);
      }
      return Optional.empty();
    } catch (RestClientException ex) {
      if (log.isDebugEnabled()) {
        log.debug("Could not fetch store address for {}: {}", storeUid, ex.getMessage());
      }
      return Optional.empty();
    }
  }

  public List<StoreOfferDto> getActiveOffers(UUID storeUid) {
    try {
      var requestBuilder = restClient.get().uri("/v1/stores/{storeUid}/offers", storeUid);
      applyServiceAuth(requestBuilder);
      StoreOfferDto[] offers = requestBuilder.retrieve().body(StoreOfferDto[].class);
      return offers != null ? Arrays.asList(offers) : List.of();
    } catch (RestClientException ex) {
      if (log.isWarnEnabled()) {
        log.warn(
            "Unable to fetch active offers for store {} from Store Service: {}",
            storeUid,
            ex.getMessage());
      }
      return List.of();
    }
  }

  private void handleBadRequest(
      UUID storeUid, UUID productUid, HttpClientErrorException.BadRequest ex) {
    if (log.isWarnEnabled()) {
      log.warn(
          "Insufficient stock on store {} product {}: {}",
          storeUid,
          productUid,
          ex.getResponseBodyAsString());
    }
    throw new InsufficientStockException(
        "Stock insuffisant pour le produit " + productUid + " auprès du commerce " + storeUid, ex);
  }

  private void handleClientException(UUID storeUid, UUID productUid, RestClientException ex) {
    if (log.isErrorEnabled()) {
      log.error(
          "Failed to communicate with Store Service for store {} product {}: {}",
          storeUid,
          productUid,
          ex.getMessage());
    }
    throw new StoreServiceUnavailableException(
        "Impossible de joindre le service des commerces pour la réservation du stock", ex);
  }
}
