package fr.miage.collectivit.salesservice.service.pickup;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase.OrderDetails;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.event.OrderReadyForPickupEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderItemResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification.OrderReadyEmailService;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification.ReceiptPdfService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderReadyEmailService Tests (SLE-52 / SLE-280)")
class OrderReadyEmailServiceTest {

  private static final UUID STORE_UID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Mock private ObjectProvider<JavaMailSender> mailSenderProvider;
  @Mock private JavaMailSender javaMailSender;
  @Mock private ReceiptPdfService receiptPdfService;
  @Mock private ManageOrdersUseCase orderProcessingService;
  @Mock private StoreGatewayPort storeClient;

  private OrderReadyEmailService emailService;

  @BeforeEach
  void setUp() {
    emailService =
        new OrderReadyEmailService(
            mailSenderProvider,
            receiptPdfService,
            orderProcessingService,
            storeClient,
            "contact@shop-loc.fr");
  }

  private OrderReadyForPickupEvent sampleEvent(String email) {
    OrderItemResponse item =
        new OrderItemResponse(
            UUID.randomUUID(),
            STORE_UID,
            "Boulangerie du Centre",
            UUID.randomUUID(),
            "Baguette Tradition",
            new BigDecimal("1.35"),
            2,
            new BigDecimal("2.70"));
    return new OrderReadyForPickupEvent(
        "CMD-CC-20261207-7777",
        "cust-1",
        email,
        "ABC1234",
        STORE_UID,
        "Boulangerie du Centre",
        Instant.now().plus(4, ChronoUnit.HOURS),
        new BigDecimal("2.70"),
        List.of(item),
        false);
  }

  @Test
  @DisplayName(
      "Should dispatch HTML email with QR code and updated PDF receipt when mail sender is configured")
  void shouldSendOrderReadyEmailWithPdfAndQrCode() {
    OrderReadyForPickupEvent event = sampleEvent("citoyen@lille.fr");
    OrderResponse orderResponse =
        new OrderResponse(
            UUID.randomUUID(),
            event.orderReference(),
            "cust-1",
            "citoyen@lille.fr",
            "ABC1234",
            new BigDecimal("2.70"),
            "EUR",
            "PAID",
            Instant.now().plusSeconds(1800),
            Instant.now(),
            List.of(),
            event.items());

    when(storeClient.getStoreAddress(STORE_UID)).thenReturn(Optional.of("12 Rue Nationale, Lille"));
    OrderDetails details =
        new OrderDetails(
            orderResponse.uid(),
            orderResponse.orderReference(),
            orderResponse.customerId(),
            orderResponse.customerEmail(),
            orderResponse.clientCode(),
            orderResponse.totalAmount(),
            orderResponse.currency(),
            orderResponse.status(),
            orderResponse.expiresAt(),
            orderResponse.createdAt(),
            List.of(),
            List.of(),
            null,
            null,
            0,
            BigDecimal.ZERO,
            List.of());
    when(orderProcessingService.findOrderDetails(event.orderReference()))
        .thenReturn(Optional.of(details));
    when(receiptPdfService.generateReceiptPdf(any())).thenReturn("%PDF-1.4 dummy".getBytes());
    when(mailSenderProvider.getIfAvailable()).thenReturn(javaMailSender);

    MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
    when(javaMailSender.createMimeMessage()).thenReturn(mimeMessage);

    emailService.sendOrderReadyEmailAsync(event);

    verify(javaMailSender).send(any(MimeMessage.class));
  }

  @Test
  @DisplayName("Should simulate delivery safely when JavaMailSender is not configured")
  void shouldSimulateDeliverySafelyWhenMailSenderUnavailable() {
    OrderReadyForPickupEvent event = sampleEvent("citoyen@lille.fr");
    when(mailSenderProvider.getIfAvailable()).thenReturn(null);

    emailService.sendOrderReadyEmailAsync(event);

    verify(javaMailSender, never()).send(any(MimeMessage.class));
  }

  @Test
  @DisplayName("Should skip email transmission when recipient email is missing")
  void shouldSkipWhenRecipientMissing() {
    OrderReadyForPickupEvent event = sampleEvent("  ");

    emailService.sendOrderReadyEmailAsync(event);

    verify(mailSenderProvider, never()).getIfAvailable();
  }
}
