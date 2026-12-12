package fr.miage.collectivit.salesservice.infrastructure.client;

import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.MerchantLoyaltyRateDto;
import fr.miage.collectivit.salesservice.infrastructure.security.ServiceTokenProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Setter
@Component
public class LoyaltyRateClient {

  private final ServiceTokenProvider serviceTokenProvider;
  private RestClient restClient;

  @Autowired
  public LoyaltyRateClient(
      RestClient.Builder restClientBuilder,
      ServiceTokenProvider serviceTokenProvider,
      @Value("${services.loyalty.url:http://loyalty-service:8080}") String loyaltyServiceUrl) {
    this.serviceTokenProvider = serviceTokenProvider;
    this.restClient = restClientBuilder.baseUrl(loyaltyServiceUrl).build();
  }

  public LoyaltyRateClient(ServiceTokenProvider serviceTokenProvider, String loyaltyServiceUrl) {
    this.serviceTokenProvider = serviceTokenProvider;
    this.restClient =
        RestClient.builder()
            .baseUrl(loyaltyServiceUrl)
            .requestFactory(createClientHttpRequestFactory())
            .build();
  }

  @SuppressWarnings("PMD.CloseResource")
  private static ClientHttpRequestFactory createClientHttpRequestFactory() {
    HttpClient httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(Duration.ofSeconds(5));
    return factory;
  }

  public LoyaltyRateClient(RestClient restClient) {
    this(null, restClient);
  }

  public LoyaltyRateClient(ServiceTokenProvider serviceTokenProvider, RestClient restClient) {
    this.serviceTokenProvider = serviceTokenProvider;
    this.restClient = restClient;
  }

  public MerchantLoyaltyRateDto getStoreLoyaltyRate(UUID storeUid) {
    String token =
        serviceTokenProvider != null ? serviceTokenProvider.generateServiceToken() : null;
    try {
      var requestBuilder = restClient.get().uri("/v1/loyalty/merchants/{storeUid}/rates", storeUid);
      if (token != null && !token.isBlank()) {
        requestBuilder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
      }
      MerchantLoyaltyRateDto rate =
          requestBuilder
              .retrieve()
              .onStatus(
                  HttpStatusCode::is4xxClientError,
                  (request, response) -> {
                    if (log.isDebugEnabled()) {
                      log.debug(
                          "Custom loyalty rate not found for store {} (status {}), using default",
                          storeUid,
                          response.getStatusCode());
                    }
                  })
              .body(MerchantLoyaltyRateDto.class);

      if (rate != null && rate.euroAmount() != null && rate.pointsReward() != null) {
        return rate;
      }
    } catch (RestClientException ex) {
      if (log.isWarnEnabled()) {
        log.warn(
            "Unable to query loyalty rates for store {} from Loyalty Service: {}. Falling back to default rate.",
            storeUid,
            ex.getMessage());
      }
    }
    return MerchantLoyaltyRateDto.defaultForStore(storeUid);
  }

  public boolean isUserVfp(String userId) {
    return isUserVfp(userId, null);
  }

  public boolean isUserVfp(String userId, String callerBearerToken) {
    if (userId == null || userId.isBlank()) {
      return false;
    }
    try {
      Map<?, ?> response = fetchVfpStatus(userId.trim(), callerBearerToken);
      return response != null && Boolean.TRUE.equals(response.get("isVfp"));
    } catch (HttpClientErrorException.NotFound ex) {
      if (log.isDebugEnabled()) {
        log.debug("No VFP status record found for user {} in Loyalty Service.", userId);
      }
      return false;
    } catch (RestClientException ex) {
      if (log.isWarnEnabled()) {
        log.warn(
            "Unable to query VFP status for user {} from Loyalty Service: {}. Assuming non-VFP.",
            userId,
            ex.getMessage());
      }
      return false;
    }
  }

  private Map<?, ?> fetchVfpStatus(String userId, String callerBearerToken) {
    var requestBuilder = restClient.get().uri("/v1/loyalty/users/{userId}/vfp-status", userId);
    String token = resolveVfpBearerToken(callerBearerToken);
    if (token != null && !token.isBlank()) {
      requestBuilder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
    return requestBuilder.retrieve().body(Map.class);
  }

  private String resolveVfpBearerToken(String callerBearerToken) {
    if (callerBearerToken != null && !callerBearerToken.isBlank()) {
      String trimmed = callerBearerToken.trim();
      return trimmed.regionMatches(true, 0, "Bearer ", 0, 7)
          ? trimmed.substring(7).trim()
          : trimmed;
    }
    return serviceTokenProvider != null ? serviceTokenProvider.generateServiceToken() : null;
  }
}
