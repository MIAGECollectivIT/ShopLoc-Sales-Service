package fr.miage.collectivit.salesservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPhysicalSaleUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPhysicalSaleUseCase.RecordPhysicalSaleCommand;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.GlobalExceptionHandler;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.PhysicalSaleController;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PhysicalSaleRequest;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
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
@DisplayName("PhysicalSaleController WebMvc Tests")
class PhysicalSaleControllerTest {

  @Mock private ProcessPhysicalSaleUseCase physicalSaleService;
  @Mock private StoreGatewayPort storeClient;

  private MockMvc mockMvc;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new PhysicalSaleController(physicalSaleService, storeClient))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    objectMapper = new ObjectMapper();
    objectMapper.registerModule(new JavaTimeModule());
  }

  @Test
  @DisplayName("POST /v1/sales/physical should return 201 Created for MERCHANT")
  void shouldRecordPhysicalSale() throws Exception {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    UUID saleUid = UUID.fromString("99999999-9999-9999-9999-999999999999");
    PhysicalSaleRequest request =
        new PhysicalSaleRequest(
            storeUid, "CLI-9999", "cust-1", new BigDecimal("25.00"), "EUR", "CARD");

    PhysicalSaleTransaction tx =
        PhysicalSaleTransaction.builder()
            .uid(saleUid)
            .transactionReference("TX-PHYS-1234")
            .storeUid(storeUid)
            .merchantId("merchant-1")
            .clientCode("CLI-9999")
            .customerId("cust-1")
            .amount(new BigDecimal("25.00"))
            .currency("EUR")
            .pointsEarned(new BigDecimal("5.0"))
            .pointsRateApplied("5 EUR = 1 PTS")
            .paymentMethod("CARD")
            .status("COMPLETED")
            .createdAt(Instant.now())
            .build();

    when(storeClient.getMerchantStoreUids(any())).thenReturn(Set.of(storeUid));
    when(physicalSaleService.recordPhysicalSale(
            any(RecordPhysicalSaleCommand.class), eq("merchant-1")))
        .thenReturn(tx);

    mockMvc
        .perform(
            post("/v1/sales/physical")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, "MERCHANT")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "merchant-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.uid").value(saleUid.toString()))
        .andExpect(jsonPath("$.storeUid").value(storeUid.toString()))
        .andExpect(jsonPath("$.transactionReference").value("TX-PHYS-1234"));
  }

  @Test
  @DisplayName("GET /v1/sales/physical/{ref} should return 200 OK for owner merchant")
  void shouldAllowOwnerMerchantToViewPhysicalSale() throws Exception {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    PhysicalSaleTransaction tx =
        PhysicalSaleTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference("TX-PHYS-1234")
            .storeUid(storeUid)
            .merchantId("merchant-1")
            .clientCode("CLI-9999")
            .customerId("cust-1")
            .amount(new BigDecimal("25.00"))
            .currency("EUR")
            .pointsEarned(new BigDecimal("5.0"))
            .pointsRateApplied("5 EUR = 1 PTS")
            .paymentMethod("CARD")
            .status("COMPLETED")
            .createdAt(Instant.now())
            .build();

    when(physicalSaleService.getPhysicalSaleByReference("TX-PHYS-1234")).thenReturn(tx);

    mockMvc
        .perform(
            get("/v1/sales/physical/TX-PHYS-1234")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, "MERCHANT")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "merchant-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.transactionReference").value("TX-PHYS-1234"));
  }

  @Test
  @DisplayName("GET /v1/sales/physical/{ref} should return 403 Forbidden for other merchant")
  void shouldDenyOtherMerchantAccess() throws Exception {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    PhysicalSaleTransaction tx =
        PhysicalSaleTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference("TX-PHYS-1234")
            .storeUid(storeUid)
            .merchantId("merchant-1")
            .clientCode("CLI-9999")
            .customerId("cust-1")
            .amount(new BigDecimal("25.00"))
            .currency("EUR")
            .pointsEarned(new BigDecimal("5.0"))
            .pointsRateApplied("5 EUR = 1 PTS")
            .paymentMethod("CARD")
            .status("COMPLETED")
            .createdAt(Instant.now())
            .build();

    when(physicalSaleService.getPhysicalSaleByReference("TX-PHYS-1234")).thenReturn(tx);

    mockMvc
        .perform(
            get("/v1/sales/physical/TX-PHYS-1234")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, "MERCHANT")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "other-merchant"))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName(
      "GET /v1/sales/physical/{ref} should return 403 when customerId is null and caller is CLIENT")
  void shouldDenyClientWhenCustomerIdNull() throws Exception {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    PhysicalSaleTransaction tx =
        PhysicalSaleTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference("TX-PHYS-1234")
            .storeUid(storeUid)
            .merchantId("merchant-1")
            .clientCode("CLI-9999")
            .customerId(null)
            .amount(new BigDecimal("25.00"))
            .currency("EUR")
            .pointsEarned(new BigDecimal("5.0"))
            .pointsRateApplied("5 EUR = 1 PTS")
            .paymentMethod("CARD")
            .status("COMPLETED")
            .createdAt(Instant.now())
            .build();

    when(physicalSaleService.getPhysicalSaleByReference("TX-PHYS-1234")).thenReturn(tx);

    mockMvc
        .perform(
            get("/v1/sales/physical/TX-PHYS-1234")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, "CLIENT")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, "cust-1"))
        .andExpect(status().isForbidden());
  }
}
