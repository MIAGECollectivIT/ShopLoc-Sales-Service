package fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrdersUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.event.OrderReadyForPickupEvent;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderResponse;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends automated HTML notification emails when a merchant validates Click & Collect order
 * readiness and fixes (or updates) a pickup deadline (SLE-52 / SLE-280).
 */
@Slf4j
@Service
@SuppressWarnings({
  "PMD.GuardLogStatement",
  "PMD.AvoidCatchingGenericException",
  "PMD.LawOfDemeter"
})
public class OrderReadyEmailService {

  private static final DateTimeFormatter DEADLINE_FORMATTER =
      DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH'h'mm", Locale.FRENCH)
          .withZone(ZoneId.of("Europe/Paris"));

  private final ObjectProvider<JavaMailSender> mailSenderProvider;
  private final ReceiptPdfService receiptPdfService;
  private final ManageOrdersUseCase orderProcessingService;
  private final StoreGatewayPort storeClient;
  private final String fromEmail;

  @Autowired
  public OrderReadyEmailService(
      ObjectProvider<JavaMailSender> mailSenderProvider,
      ReceiptPdfService receiptPdfService,
      ManageOrdersUseCase orderProcessingService,
      StoreGatewayPort storeClient,
      @Value("${spring.mail.from:contact@shop-loc.fr}") String fromEmail) {
    this.mailSenderProvider = mailSenderProvider;
    this.receiptPdfService = receiptPdfService;
    this.orderProcessingService = orderProcessingService;
    this.storeClient = storeClient;
    this.fromEmail = fromEmail;
  }

  @Async
  public void sendOrderReadyEmailAsync(OrderReadyForPickupEvent event) {
    if (event == null || event.customerEmail() == null || event.customerEmail().isBlank()) {
      log.warn("Skipping order ready email: missing customer email");
      return;
    }

    JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
    if (mailSender == null) {
      log.info(
          "JavaMailSender not configured. Simulated pickup ready email for order {} store {}",
          event.orderReference(),
          event.storeName());
      return;
    }

    try {
      MimeMessage mimeMessage = composeMimeMessage(mailSender, event);
      mailSender.send(mimeMessage);
      log.info(
          "Order ready email successfully sent to {} for order {}",
          event.customerEmail(),
          event.orderReference());
    } catch (Exception ex) {
      log.error(
          "Failed to dispatch order ready email for order {} store {}: {}",
          event.orderReference(),
          event.storeUid(),
          ex.getMessage(),
          ex);
    }
  }

  private MimeMessage composeMimeMessage(JavaMailSender mailSender, OrderReadyForPickupEvent event)
      throws MessagingException {
    String storeLabel =
        (event.storeName() == null || event.storeName().isBlank())
            ? "votre commerçant partenaire"
            : event.storeName();
    String storeAddress = resolveStoreAddress(event.storeUid());
    String formattedDeadline = DEADLINE_FORMATTER.format(event.pickupDeadline());
    byte[] qrPngBytes = generateQrCodePng(event);
    byte[] pdfBytes = resolveUpdatedPdfBytes(event.orderReference());

    MimeMessage mimeMessage = mailSender.createMimeMessage();
    MimeMessageHelper helper =
        new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());

    helper.setFrom(fromEmail);
    helper.setTo(event.customerEmail().trim());
    helper.setSubject(OrderReadyEmailTemplateBuilder.buildSubject(event, storeLabel));

    boolean hasQr = qrPngBytes.length > 0;
    helper.setText(
        OrderReadyEmailTemplateBuilder.buildHtmlBody(
            event, storeLabel, storeAddress, formattedDeadline, hasQr),
        true);

    attachAssets(helper, event.orderReference(), qrPngBytes, pdfBytes);
    return mimeMessage;
  }

  private static void attachAssets(
      MimeMessageHelper helper, String orderRef, byte[] qrPngBytes, byte[] pdfBytes)
      throws MessagingException {
    if (qrPngBytes.length > 0) {
      helper.addInline("pickupQrCode", new ByteArrayResource(qrPngBytes), "image/png");
    }
    if (pdfBytes.length > 0) {
      String filename = "bon-de-retrait-" + orderRef + ".pdf";
      helper.addAttachment(filename, new ByteArrayResource(pdfBytes), "application/pdf");
    }
  }

  private String resolveStoreAddress(UUID storeUid) {
    if (storeClient == null || storeUid == null) {
      return null;
    }
    return storeClient.getStoreAddress(storeUid).orElse(null);
  }

  private byte[] resolveUpdatedPdfBytes(String orderReference) {
    if (orderProcessingService == null || receiptPdfService == null || orderReference == null) {
      return new byte[0];
    }
    try {
      Optional<OrderResponse> orderOpt =
          orderProcessingService.findOrderDetails(orderReference).map(OrderResponse::fromDomain);
      if (orderOpt.isPresent()) {
        return receiptPdfService.generateReceiptPdf(orderOpt.get());
      }
    } catch (Exception ex) {
      log.warn("Could not attach updated PDF receipt for {}: {}", orderReference, ex.getMessage());
    }
    return new byte[0];
  }

  private static byte[] generateQrCodePng(OrderReadyForPickupEvent event) {
    String codeToEncode =
        (event.clientCode() == null || event.clientCode().isBlank())
            ? event.orderReference()
            : event.clientCode();
    if (codeToEncode == null || codeToEncode.isBlank()) {
      return new byte[0];
    }
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      QRCodeWriter qrCodeWriter = new QRCodeWriter();
      BitMatrix bitMatrix =
          qrCodeWriter.encode(codeToEncode.trim(), BarcodeFormat.QR_CODE, 160, 160);
      MatrixToImageWriter.writeToStream(bitMatrix, "PNG", out);
      return out.toByteArray();
    } catch (Exception ex) {
      log.warn("Could not generate inline QR code PNG: {}", ex.getMessage());
      return new byte[0];
    }
  }
}
