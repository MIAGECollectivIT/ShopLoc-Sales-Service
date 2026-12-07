package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.WalletAuditService;
import fr.miage.collectivit.salesservice.application.service.WalletService;
import fr.miage.collectivit.salesservice.domain.exception.InsufficientWalletBalanceException;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.model.WalletTransactionType;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.DebitWalletCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.ReloadWalletCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.WalletSnapshot;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase.AuthorizePaymentCommand;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("WalletService Unit Tests (SLE-15, SLE-17, SLE-18)")
class WalletServiceTest {

  @Mock private WalletPersistencePort walletRepository;
  @Mock private WalletTransactionPersistencePort walletTransactionRepository;
  @Mock private ProcessPaymentUseCase paymentService;
  @Mock private WalletAuditService walletAuditService;

  @InjectMocks private WalletService walletService;

  private static final String USER_ID = "a1b2c3d4-e5f6-4a5b-8c9d-0e1f2a3b4c5d";
  private static final UUID WALLET_UID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID STORE_UID = UUID.fromString("22222222-2222-2222-2222-222222222222");
  private Wallet wallet;

  @BeforeEach
  void setUp() {
    wallet =
        Wallet.builder()
            .id(1L)
            .uid(WALLET_UID)
            .userId(USER_ID)
            .balance(new BigDecimal("20.00"))
            .currency("EUR")
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
  }

  @Test
  @DisplayName("SLE-17: Consult wallet balance in real time")
  void shouldReturnExistingWalletBalance() {
    when(walletRepository.findByUserId(USER_ID)).thenReturn(Optional.of(wallet));

    WalletSnapshot response = walletService.getWallet(USER_ID);

    assertThat(response.wallet().getUserId()).isEqualTo(USER_ID);
    assertThat(response.wallet().getBalance()).isEqualByComparingTo("20.00");
    assertThat(response.wallet().getCurrency()).isEqualTo("EUR");
  }

  @Test
  @DisplayName("SLE-17: Return zero balance when wallet does not exist yet")
  void shouldReturnZeroBalanceForNewUser() {
    when(walletRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

    WalletSnapshot response = walletService.getWallet(USER_ID);

    assertThat(response.wallet().getUserId()).isEqualTo(USER_ID);
    assertThat(response.wallet().getBalance()).isEqualByComparingTo("0.00");
  }

  @Test
  @DisplayName("SLE-15: Reload wallet with valid amount between 5€ and 100€")
  void shouldReloadWalletSuccessfully() {
    when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
    when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));

    PaymentTransaction mockAuth =
        PaymentTransaction.builder()
            .status("TRANSACTION_APPROVED")
            .authorizationCode("AUTH-999")
            .transactionId("TX-123")
            .amount(new BigDecimal("30.00"))
            .currency("EUR")
            .reference("WRL-12345")
            .createdAt(Instant.now())
            .build();
    when(paymentService.authorizePayment(any(AuthorizePaymentCommand.class), eq(USER_ID)))
        .thenReturn(mockAuth);

    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("30.00"), "tok_visa_4242", null);

    WalletSnapshot response = walletService.reload(USER_ID, reloadRequest);

    assertThat(response.wallet().getBalance()).isEqualByComparingTo("50.00");
    verify(walletTransactionRepository).save(any(WalletTransaction.class));
  }

  @Test
  @DisplayName(
      "SLE-15: Replay existing wallet without charging when idempotency key already processed")
  void shouldReplayExistingTransactionWhenIdempotencyKeyMatches() {
    WalletTransaction existingTx =
        WalletTransaction.builder()
            .id(99L)
            .userId(USER_ID)
            .transactionReference("WTX-EXISTING")
            .amount(new BigDecimal("30.00"))
            .type(WalletTransactionType.TOPUP)
            .status("SUCCESS")
            .idempotencyKey("idem-key-duplicate")
            .balanceAfter(new BigDecimal("20.00"))
            .createdAt(Instant.now())
            .build();

    when(walletTransactionRepository.findByUserIdAndIdempotencyKey(USER_ID, "idem-key-duplicate"))
        .thenReturn(Optional.of(existingTx));
    when(walletRepository.findByUserId(USER_ID)).thenReturn(Optional.of(wallet));

    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("30.00"), "tok_visa_4242", "idem-key-duplicate");

    WalletSnapshot response = walletService.reload(USER_ID, reloadRequest);

    assertThat(response.wallet().getBalance()).isEqualByComparingTo("20.00");
    verify(paymentService, never()).authorizePayment(any(), any());
    verify(walletRepository, never()).save(any());
  }

  @Test
  @DisplayName("SLE-15: Reject reload when 7-day rolling limit (250 €) is exceeded")
  void shouldRejectReloadWhenWeeklyLimitExceeded() {
    when(walletTransactionRepository.sumAmountByUserIdAndTypeAndCreatedAtAfter(
            eq(USER_ID), eq(WalletTransactionType.TOPUP), any(Instant.class)))
        .thenReturn(new BigDecimal("230.00"));

    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("30.00"), "tok_visa_4242", null);

    assertThatThrownBy(() -> walletService.reload(USER_ID, reloadRequest))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Plafond hebdomadaire de rechargement dépassé");

    verify(paymentService, never()).authorizePayment(any(), any());
  }

  @Test
  @DisplayName("SLE-15: Calculate remaining weekly reload limit accurately")
  void shouldCalculateRemainingWeeklyLimitCorrectly() {
    when(walletTransactionRepository.sumAmountByUserIdAndTypeAndCreatedAtAfter(
            eq(USER_ID), eq(WalletTransactionType.TOPUP), any(Instant.class)))
        .thenReturn(new BigDecimal("80.00"));

    BigDecimal remaining = walletService.getWeeklyReloadRemaining(USER_ID);

    assertThat(remaining).isEqualByComparingTo("170.00");
  }

  @Test
  @DisplayName("SLE-15: Reject reload when idempotency key is expired (> 24h)")
  void shouldRejectReloadWhenIdempotencyKeyExpired() {
    WalletTransaction oldTx =
        WalletTransaction.builder()
            .id(99L)
            .userId(USER_ID)
            .transactionReference("WTX-OLD")
            .amount(new BigDecimal("30.00"))
            .type(WalletTransactionType.TOPUP)
            .status("SUCCESS")
            .idempotencyKey("idem-expired")
            .balanceAfter(new BigDecimal("20.00"))
            .createdAt(Instant.now().minus(25, java.time.temporal.ChronoUnit.HOURS))
            .build();

    when(walletTransactionRepository.findByUserIdAndIdempotencyKey(USER_ID, "idem-expired"))
        .thenReturn(Optional.of(oldTx));

    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("30.00"), "tok_visa_4242", "idem-expired");

    assertThatThrownBy(() -> walletService.reload(USER_ID, reloadRequest))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("La clé d'idempotence a expiré");

    verify(paymentService, never()).authorizePayment(any(), any());
  }

  @Test
  @DisplayName(
      "SLE-15: Do not credit wallet when bank payment fails with exception and record audit failure")
  void shouldNotCreditWalletWhenBankFails() {
    when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
    when(paymentService.authorizePayment(any(AuthorizePaymentCommand.class), eq(USER_ID)))
        .thenThrow(new RuntimeException("Bank gateway communication error"));

    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("30.00"), "tok_visa_4242", null);

    assertThatThrownBy(() -> walletService.reload(USER_ID, reloadRequest))
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("Bank gateway communication error");

    verify(walletRepository, never()).save(any(Wallet.class));
    verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    verify(walletAuditService)
        .recordFailedReload(
            eq(USER_ID), eq(new BigDecimal("30.00")), eq("Bank gateway communication error"));
  }

  @Test
  @DisplayName("SLE-17: Automatically provision wallet entity when it does not exist")
  void shouldProvisionNewWalletEntity() {
    when(walletRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
    when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));

    Wallet created = walletService.getOrCreateWalletEntity(USER_ID);

    assertThat(created.getUserId()).isEqualTo(USER_ID);
    assertThat(created.getBalance()).isEqualByComparingTo("0.00");
    assertThat(created.getCurrency()).isEqualTo("EUR");
    verify(walletRepository).save(any(Wallet.class));
  }

  @Test
  @DisplayName(
      "SLE-17: Recover and retrieve wallet when concurrent thread creates wallet simultaneously")
  void shouldHandleConcurrentWalletCreationGracefully() {
    when(walletRepository.findByUserId(USER_ID))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(wallet));
    when(walletRepository.save(any(Wallet.class)))
        .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

    Wallet created = walletService.getOrCreateWalletEntity(USER_ID);

    assertThat(created).isNotNull();
    assertThat(created.getUserId()).isEqualTo(USER_ID);
    assertThat(created.getBalance()).isEqualByComparingTo("20.00");
  }

  @Test
  @DisplayName("SLE-15: Reject reload below strict floor 5.00 €")
  void shouldRejectReloadBelowMinimum() {
    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("4.99"), "tok_visa_4242", null);

    assertThatThrownBy(() -> walletService.reload(USER_ID, reloadRequest))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Le montant minimum de rechargement est de 5.00 €");
  }

  @Test
  @DisplayName("SLE-15: Reject reload above strict ceiling 100.00 €")
  void shouldRejectReloadAboveMaximum() {
    ReloadWalletCommand reloadRequest =
        new ReloadWalletCommand(new BigDecimal("100.01"), "tok_visa_4242", null);

    assertThatThrownBy(() -> walletService.reload(USER_ID, reloadRequest))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Le montant maximum de rechargement est de 100.00 €");
  }

  @Test
  @DisplayName("SLE-18: Debit wallet for in-store purchase with partner store name")
  void shouldDebitWalletSuccessfully() {
    when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
    when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));

    DebitWalletCommand debitRequest =
        new DebitWalletCommand(
            new BigDecimal("12.50"),
            STORE_UID,
            "Boulangerie Le Moulin Doré",
            "ORD-123",
            "Achat pain");

    WalletSnapshot response = walletService.debit(USER_ID, debitRequest);

    assertThat(response.wallet().getBalance()).isEqualByComparingTo("7.50");
    verify(walletTransactionRepository).save(any(WalletTransaction.class));
  }

  @Test
  @DisplayName("SLE-18: Reject debit when wallet funds are insufficient")
  void shouldRejectDebitWhenInsufficientFunds() {
    when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));

    DebitWalletCommand debitRequest =
        new DebitWalletCommand(
            new BigDecimal("25.00"),
            STORE_UID,
            "Boulangerie Le Moulin Doré",
            "ORD-123",
            "Achat pain");

    assertThatThrownBy(() -> walletService.debit(USER_ID, debitRequest))
        .isInstanceOf(InsufficientWalletBalanceException.class)
        .hasMessageContaining("Solde insuffisant");
  }

  @Test
  @DisplayName("SLE-18: Retrieve ordered transaction history (newest first)")
  void shouldReturnOrderedTransactionHistory() {
    WalletTransaction tx1 =
        WalletTransaction.builder()
            .id(1L)
            .uid(UUID.randomUUID())
            .userId(USER_ID)
            .transactionReference("WTX-001")
            .amount(new BigDecimal("20.00"))
            .type(WalletTransactionType.TOPUP)
            .status("SUCCESS")
            .balanceAfter(new BigDecimal("20.00"))
            .createdAt(Instant.now().minusSeconds(3600))
            .build();

    WalletTransaction tx2 =
        WalletTransaction.builder()
            .id(2L)
            .uid(UUID.randomUUID())
            .userId(USER_ID)
            .transactionReference("WTX-002")
            .amount(new BigDecimal("5.00"))
            .type(WalletTransactionType.DEBIT)
            .storeUid(STORE_UID)
            .storeName("Boulangerie Le Moulin Doré")
            .status("SUCCESS")
            .balanceAfter(new BigDecimal("15.00"))
            .createdAt(Instant.now())
            .build();

    when(walletTransactionRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
        .thenReturn(List.of(tx2, tx1));

    List<WalletTransaction> history = walletService.findTransactionsByUser(USER_ID);

    assertThat(history).hasSize(2);
    assertThat(history.get(0).getUid()).isEqualTo(tx2.getUid());
    assertThat(history.get(0).getStoreUid()).isEqualTo(STORE_UID);
    assertThat(history.get(0).getTransactionReference()).isEqualTo("WTX-002");
    assertThat(history.get(0).getStoreName()).isEqualTo("Boulangerie Le Moulin Doré");
    assertThat(history.get(0).getType()).isEqualTo(WalletTransactionType.DEBIT);
    assertThat(history.get(1).getTransactionReference()).isEqualTo("WTX-001");
    assertThat(history.get(1).getType()).isEqualTo(WalletTransactionType.TOPUP);
  }
}
