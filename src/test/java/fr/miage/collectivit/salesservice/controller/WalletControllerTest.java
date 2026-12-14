package fr.miage.collectivit.salesservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.DebitWalletCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.ReloadWalletCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.WalletSnapshot;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.GlobalExceptionHandler;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.WalletController;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletDebitRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletReloadRequest;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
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
@DisplayName("WalletController WebMvc Tests (SLE-15, SLE-17, SLE-18)")
class WalletControllerTest {

  @Mock private ManageWalletUseCase walletService;

  private MockMvc mockMvc;
  private ObjectMapper objectMapper;

  private static final String USER_ID = "a1b2c3d4-e5f6-4a5b-8c9d-0e1f2a3b4c5d";
  private static final UUID WALLET_UID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID STORE_UID_1 = UUID.fromString("22222222-2222-2222-2222-222222222221");
  private static final UUID STORE_UID_2 = UUID.fromString("22222222-2222-2222-2222-222222222222");

  @BeforeEach
  void setUp() {
    WalletController controller = new WalletController(walletService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    objectMapper = new ObjectMapper();
  }

  @Test
  @DisplayName("GET /v1/sales/wallet - 200 OK: Consult real-time balance (SLE-17)")
  void shouldReturnWalletBalance() throws Exception {
    WalletSnapshot snapshot =
        new WalletSnapshot(
            Wallet.builder()
                .uid(WALLET_UID)
                .userId(USER_ID)
                .balance(new BigDecimal("45.50"))
                .currency("EUR")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build(),
            null);
    when(walletService.getWallet(USER_ID)).thenReturn(snapshot);

    mockMvc
        .perform(
            get("/v1/sales/wallet")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.uid").value(WALLET_UID.toString()))
        .andExpect(jsonPath("$.userId").value(USER_ID))
        .andExpect(jsonPath("$.balance").value(45.50))
        .andExpect(jsonPath("$.currency").value("EUR"));
  }

  @Test
  @DisplayName("GET /v1/sales/wallet/users/123 - 400 Bad Request when userId is not a UUID")
  void shouldReturn400WhenRequestedUserIdIsNotUuid() throws Exception {
    mockMvc
        .perform(
            get("/v1/sales/wallet/users/123")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.ADMIN.name())
                .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400));
  }

  @Test
  @DisplayName("POST /v1/sales/wallet/reload - 200 OK: Reload wallet between 5€ and 100€ (SLE-15)")
  void shouldReloadWalletSuccessfully() throws Exception {
    WalletReloadRequest request = new WalletReloadRequest(new BigDecimal("25.00"), "tok_visa");
    WalletSnapshot snapshot =
        new WalletSnapshot(
            Wallet.builder()
                .uid(WALLET_UID)
                .userId(USER_ID)
                .balance(new BigDecimal("70.50"))
                .currency("EUR")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build(),
            null);
    when(walletService.reload(eq(USER_ID), any(ReloadWalletCommand.class))).thenReturn(snapshot);

    mockMvc
        .perform(
            post("/v1/sales/wallet/reload")
                .header("X-Idempotency-Key", "idem-uuid-12345")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.balance").value(70.50));
  }

  @Test
  @DisplayName(
      "POST /v1/sales/wallet/reload - 400 Bad Request: Below 5.00 € minimum floor (SLE-15)")
  void shouldRejectReloadBelow5Euros() throws Exception {
    WalletReloadRequest request = new WalletReloadRequest(new BigDecimal("4.00"), "tok_visa");

    mockMvc
        .perform(
            post("/v1/sales/wallet/reload")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.amount").exists());
  }

  @Test
  @DisplayName(
      "POST /v1/sales/wallet/reload - 400 Bad Request: Above 100.00 € maximum ceiling (SLE-15)")
  void shouldRejectReloadAbove100Euros() throws Exception {
    WalletReloadRequest request = new WalletReloadRequest(new BigDecimal("105.00"), "tok_visa");

    mockMvc
        .perform(
            post("/v1/sales/wallet/reload")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.amount").exists());
  }

  @Test
  @DisplayName("GET /v1/sales/wallet/transactions - 200 OK: Retrieve transaction history (SLE-18)")
  void shouldReturnTransactionHistory() throws Exception {
    WalletTransaction tx1 =
        WalletTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference("WTX-001")
            .amount(new BigDecimal("20.00"))
            .type(WalletTransactionType.TOPUP)
            .status("SUCCESS")
            .paymentReference("PAY-1")
            .description("Rechargement CB")
            .balanceAfter(new BigDecimal("20.00"))
            .createdAt(Instant.now())
            .build();

    WalletTransaction tx2 =
        WalletTransaction.builder()
            .uid(UUID.randomUUID())
            .transactionReference("WTX-002")
            .amount(new BigDecimal("8.50"))
            .type(WalletTransactionType.DEBIT)
            .status("SUCCESS")
            .storeUid(STORE_UID_1)
            .storeName("Boulangerie Le Moulin Doré")
            .orderReference("ORD-001")
            .description("Achat pain")
            .balanceAfter(new BigDecimal("11.50"))
            .createdAt(Instant.now())
            .build();

    when(walletService.findTransactionsByUser(USER_ID)).thenReturn(List.of(tx2, tx1));

    mockMvc
        .perform(
            get("/v1/sales/wallet/transactions")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].storeUid").value(STORE_UID_1.toString()))
        .andExpect(jsonPath("$[0].storeName").value("Boulangerie Le Moulin Doré"))
        .andExpect(jsonPath("$[0].type").value("DEBIT"))
        .andExpect(jsonPath("$[1].type").value("TOPUP"));
  }

  @Test
  @DisplayName("POST /v1/sales/wallet/debit - 200 OK: Debit wallet for store purchase (SLE-18)")
  void shouldDebitWalletSuccessfully() throws Exception {
    WalletDebitRequest request =
        new WalletDebitRequest(
            new BigDecimal("10.00"),
            STORE_UID_2,
            "Boucherie des Halles",
            "ORD-002",
            "Achat viande");
    WalletSnapshot snapshot =
        new WalletSnapshot(
            Wallet.builder()
                .uid(WALLET_UID)
                .userId(USER_ID)
                .balance(new BigDecimal("35.50"))
                .currency("EUR")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build(),
            null);

    when(walletService.debit(eq(USER_ID), any(DebitWalletCommand.class))).thenReturn(snapshot);

    mockMvc
        .perform(
            post("/v1/sales/wallet/debit")
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ID, USER_ID)
                .requestAttr(JwtAuthInterceptor.ATTR_USER_ROLE, UserRole.CLIENT.name())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.balance").value(35.50));
  }
}
