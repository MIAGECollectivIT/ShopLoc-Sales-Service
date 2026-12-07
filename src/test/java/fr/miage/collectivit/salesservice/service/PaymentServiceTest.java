package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.application.service.PaymentService;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort.BankAuthCommand;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort.BankAuthResult;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort.TransactionApprovedMessage;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.dto.PaymentAuthorizationRequest;
import fr.miage.collectivit.salesservice.dto.PaymentAuthorizationResponse;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentService Unit Tests")
class PaymentServiceTest {

  @Mock private BankGatewayPort bankGatewayPort;
  @Mock private PaymentTransactionPersistencePort paymentTransactionPort;
  @Mock private OrderEventPublisherPort eventPublisherPort;

  private PaymentService paymentService;

  @BeforeEach
  void setUp() {
    paymentService =
        new PaymentService(bankGatewayPort, paymentTransactionPort, eventPublisherPort);
  }

  @Test
  @DisplayName(
      "Should publish TransactionApprovedMessage with PaymentTransaction uid UUID as transactionId")
  void shouldPublishTransactionApprovedWithPaymentUid() {
    String userUuid = UUID.randomUUID().toString();
    PaymentAuthorizationRequest request =
        new PaymentAuthorizationRequest(
            new BigDecimal("42.50"), "EUR", "CMD-CC-20261123-0001", "tok_visa_4242");

    BankAuthResult gatewayResponse =
        new BankAuthResult(
            PaymentTransaction.RG001_APPROVED_STATUS,
            "AUTH-1234",
            "TXN-GATEWAY-999",
            new BigDecimal("42.50"),
            "EUR",
            "CMD-CC-20261123-0001",
            "2026-11-23T14:00:00Z",
            PaymentTransaction.RG001_RULE_CODE);

    when(bankGatewayPort.authorize(any(BankAuthCommand.class))).thenReturn(gatewayResponse);
    when(paymentTransactionPort.save(any(PaymentTransaction.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    PaymentAuthorizationResponse response = paymentService.authorizePayment(request, userUuid);
    assertThat(response.status()).isEqualTo(PaymentTransaction.RG001_APPROVED_STATUS);

    ArgumentCaptor<PaymentTransaction> savedCaptor =
        ArgumentCaptor.forClass(PaymentTransaction.class);
    verify(paymentTransactionPort).save(savedCaptor.capture());
    UUID paymentUid = savedCaptor.getValue().getUid();
    assertThat(paymentUid).isNotNull();

    ArgumentCaptor<TransactionApprovedMessage> eventCaptor =
        ArgumentCaptor.forClass(TransactionApprovedMessage.class);
    verify(eventPublisherPort).publishTransactionApproved(eventCaptor.capture());
    TransactionApprovedMessage published = eventCaptor.getValue();

    assertThat(published.userId()).isEqualTo(userUuid);
    assertThat(published.transactionId()).isEqualTo(paymentUid.toString());
    assertThat(published.reference()).isEqualTo("CMD-CC-20261123-0001");
    assertThat(published.amount()).isEqualTo(42.50);
  }
}
