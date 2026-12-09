package fr.miage.collectivit.salesservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase.MerchantStoreOrder;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.GlobalExceptionHandler;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.MerchantOrderController;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.OrderNotificationController;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.ConfirmStoreOrderPickupRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.ValidateStoreOrderPickupRequest;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("MerchantOrderController & OrderNotificationController WebMvc Tests (SLE-52)")
class MerchantOrderControllerTest {

  private static final UUID STORE_UID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID OTHER_STORE = UUID.fromString("99999999-9999-9999-9999-999999999999");

  @Mock private ManageMerchantPickupUseCase merchantOrderPickupService;
  @Mock private ManageOrderNotificationsUseCase notificationService;

  private MockMvc mockMvc;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new MerchantOrderController(merchantOrderPickupService),
                new OrderNotificationController(notificationService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    objectMapper = new ObjectMapper();
    objectMapper.registerModule(new JavaTimeModule());
  }

  private MerchantStoreOrder sampleMerchantOrder(String pickupStatus, Instant deadline) {
    return new MerchantStoreOrder(
        UUID.randomUUID(),
        "CMD-CC-20261207-1000",
        STORE_UID,
        "Boulangerie du Centre",
        "ABC1234",
        "pierre.dufour@shop-loc.fr",
        "PAID",
        pickupStatus,
        new BigDecimal("4.50"),
        2,
        List.of(),
        Instant.now().minus(10, ChronoUnit.MINUTES),
        deadline,
        deadline != null ? Instant.now() : null,
        null);
  }

  @Test
  @DisplayName("GET /v1/sales/stores/{storeUid}/orders should return 200 OK for owning merchant")
  void shouldListStoreOrdersForOwningMerchant() throws Exception {
    when(merchantOrderPickupService.getStoreOrders(STORE_UID, "PENDING_PREPARATION"))
        .thenReturn(List.of(sampleMerchantOrder("PENDING_PREPARATION", null)));

    mockMvc
        .perform(
            get("/v1/sales/stores/{storeUid}/orders", STORE_UID)
                .param("status", "PENDING_PREPARATION")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].orderReference").value("CMD-CC-20261207-1000"))
        .andExpect(jsonPath("$[0].customerEmail").value("pierre.dufour@shop-loc.fr"))
        .andExpect(jsonPath("$[0].pickupStatus").value("PENDING_PREPARATION"));
  }

  @Test
  @DisplayName(
      "GET /v1/sales/stores/{storeUid}/orders should return 403 Forbidden when merchant does not own store")
  void shouldReturn403WhenMerchantDoesNotOwnStore() throws Exception {
    doThrow(new ForbiddenException("Accès refusé"))
        .when(merchantOrderPickupService)
        .verifyMerchantOwnsStore(STORE_UID, UserRole.MERCHANT.name(), "tok-merchant");

    mockMvc
        .perform(
            get("/v1/sales/stores/{storeUid}/orders", STORE_UID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName(
      "GET /v1/sales/stores/{storeUid}/orders/lookup should return matching order for pickupCode")
  void shouldLookupStoreOrderByPickupCode() throws Exception {
    Instant deadline = Instant.now().plus(2, ChronoUnit.HOURS);
    when(merchantOrderPickupService.lookupStoreOrderByPickupCode(STORE_UID, "AB12CD"))
        .thenReturn(sampleMerchantOrder("READY_FOR_PICKUP", deadline));

    mockMvc
        .perform(
            get("/v1/sales/stores/{storeUid}/orders/lookup", STORE_UID)
                .param("pickupCode", "AB12CD")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orderReference").value("CMD-CC-20261207-1000"))
        .andExpect(jsonPath("$.pickupStatus").value("READY_FOR_PICKUP"));
  }

  @Test
  @DisplayName(
      "PATCH /v1/sales/stores/{storeUid}/orders/{reference}/ready should validate pickup deadline and return 200 OK")
  void shouldValidateOrderReadyWithPickupDeadline() throws Exception {
    Instant deadline = Instant.now().plus(3, ChronoUnit.HOURS);
    when(merchantOrderPickupService.validateStoreOrderReady(
            eq(STORE_UID), eq("CMD-CC-20261207-1000"), any(Instant.class)))
        .thenReturn(sampleMerchantOrder("READY_FOR_PICKUP", deadline));

    ValidateStoreOrderPickupRequest req = new ValidateStoreOrderPickupRequest(deadline);

    mockMvc
        .perform(
            patch(
                    "/v1/sales/stores/{storeUid}/orders/{reference}/ready",
                    STORE_UID,
                    "CMD-CC-20261207-1000")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req))
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pickupStatus").value("READY_FOR_PICKUP"))
        .andExpect(jsonPath("$.pickupDeadline").isNotEmpty());
  }

  @Test
  @DisplayName(
      "PATCH /v1/sales/stores/{storeUid}/orders/{reference}/ready should return 400 Bad Request when pickupDeadline is null")
  void shouldReturn400WhenPickupDeadlineMissing() throws Exception {
    mockMvc
        .perform(
            patch(
                    "/v1/sales/stores/{storeUid}/orders/{reference}/ready",
                    STORE_UID,
                    "CMD-CC-20261207-1000")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Validation Failed"));
  }

  @Test
  @DisplayName(
      "PATCH /v1/sales/stores/{storeUid}/orders/{reference}/pickup should mark order picked up for ADMIN with valid code")
  void shouldMarkOrderPickedUpForAdmin() throws Exception {
    when(merchantOrderPickupService.markStoreOrderPickedUp(
            STORE_UID, "CMD-CC-20261207-1000", "AB12CD"))
        .thenReturn(sampleMerchantOrder("PICKED_UP", Instant.now().plus(1, ChronoUnit.HOURS)));

    ConfirmStoreOrderPickupRequest req = new ConfirmStoreOrderPickupRequest("AB12CD");

    mockMvc
        .perform(
            patch(
                    "/v1/sales/stores/{storeUid}/orders/{reference}/pickup",
                    STORE_UID,
                    "CMD-CC-20261207-1000")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req))
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.ADMIN.name()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pickupStatus").value("PICKED_UP"));
  }

  @Test
  @DisplayName(
      "PATCH /v1/sales/stores/{storeUid}/orders/{reference}/pickup should return 400 Bad Request when pickupCode is blank")
  void shouldReturn400WhenPickupCodeMissing() throws Exception {
    mockMvc
        .perform(
            patch(
                    "/v1/sales/stores/{storeUid}/orders/{reference}/pickup",
                    STORE_UID,
                    "CMD-CC-20261207-1000")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pickupCode\":\"\"}")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.MERCHANT.name())
                .requestAttr(JwtAuthInterceptor.ATTR_RAW_TOKEN, "tok-merchant"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Validation Failed"));
  }

  @Test
  @DisplayName(
      "Customer notification endpoints should list and mark notifications as read for caller")
  void shouldHandleCustomerNotifications() throws Exception {
    UUID notifUid = UUID.randomUUID();
    OrderPickupNotification notif =
        OrderPickupNotification.builder()
            .uid(notifUid)
            .orderReference("CMD-CC-20261207-1000")
            .storeUid(STORE_UID)
            .storeName("Boulangerie du Centre")
            .notificationType("ORDER_READY")
            .title("Commande prête !")
            .message("À retirer avant 19h00")
            .pickupDeadline(Instant.now().plus(2, ChronoUnit.HOURS))
            .readAt(null)
            .createdAt(Instant.now())
            .build();

    when(notificationService.findCustomerNotifications("cust-1")).thenReturn(List.of(notif));

    mockMvc
        .perform(
            get("/v1/sales/orders/notifications")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "cust-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].uid").value(notifUid.toString()))
        .andExpect(jsonPath("$[0].read").value(false));

    mockMvc
        .perform(
            post("/v1/sales/orders/notifications/read-all")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "cust-1"))
        .andExpect(status().isOk());

    verify(notificationService).markAllNotificationsRead("cust-1");
  }
}
