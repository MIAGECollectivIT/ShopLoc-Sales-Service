package fr.miage.collectivit.salesservice.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withForbiddenRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import fr.miage.collectivit.salesservice.infrastructure.client.LoyaltyRateClient;
import fr.miage.collectivit.salesservice.infrastructure.security.ServiceTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayName("LoyaltyRateClient Unit Tests")
class LoyaltyRateClientTest {

  private ServiceTokenProvider serviceTokenProvider;
  private LoyaltyRateClient loyaltyRateClient;
  private MockRestServiceServer mockServer;

  @BeforeEach
  void setUp() {
    serviceTokenProvider = mock(ServiceTokenProvider.class);
    RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8088");
    mockServer = MockRestServiceServer.bindTo(builder).build();
    loyaltyRateClient = new LoyaltyRateClient(serviceTokenProvider, builder.build());
  }

  @Test
  @DisplayName("isUserVfp forwards caller Bearer token when provided instead of M2M service token")
  void shouldForwardCallerBearerTokenForVfpStatus() {
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-vfp/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer caller-jwt-token"))
        .andRespond(
            withSuccess("{\"userId\":\"user-vfp\",\"isVfp\":true}", MediaType.APPLICATION_JSON));

    boolean result = loyaltyRateClient.isUserVfp("user-vfp", "caller-jwt-token");

    assertThat(result).isTrue();
    verifyNoInteractions(serviceTokenProvider);
    mockServer.verify();
  }

  @Test
  @DisplayName("isUserVfp strips redundant Bearer prefix from caller token")
  void shouldStripBearerPrefixWhenForwardingCallerToken() {
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-vfp/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer caller-jwt-token"))
        .andRespond(withSuccess("{\"isVfp\":true}", MediaType.APPLICATION_JSON));

    boolean result = loyaltyRateClient.isUserVfp("user-vfp", "Bearer caller-jwt-token");

    assertThat(result).isTrue();
    verifyNoInteractions(serviceTokenProvider);
    mockServer.verify();
  }

  @Test
  @DisplayName("isUserVfp falls back to M2M service token when caller token is absent")
  void shouldFallbackToServiceTokenWhenCallerTokenAbsent() {
    when(serviceTokenProvider.generateServiceToken()).thenReturn("service-m2m-token");
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-1/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer service-m2m-token"))
        .andRespond(withSuccess("{\"isVfp\":false}", MediaType.APPLICATION_JSON));

    boolean result = loyaltyRateClient.isUserVfp("user-1");

    assertThat(result).isFalse();
    verify(serviceTokenProvider).generateServiceToken();
    mockServer.verify();
  }

  @Test
  @DisplayName("isUserVfp safely returns false on HTTP 403, 404 and 503")
  void shouldReturnFalseSafelyOnErrorStatuses() {
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-403/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withForbiddenRequest());
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-404/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withResourceNotFound());
    mockServer
        .expect(requestTo("http://localhost:8088/v1/loyalty/users/user-503/vfp-status"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withServiceUnavailable());

    assertThat(loyaltyRateClient.isUserVfp("user-403", "caller-jwt")).isFalse();
    assertThat(loyaltyRateClient.isUserVfp("user-404", "caller-jwt")).isFalse();
    assertThat(loyaltyRateClient.isUserVfp("user-503", "caller-jwt")).isFalse();

    mockServer.verify();
  }
}
