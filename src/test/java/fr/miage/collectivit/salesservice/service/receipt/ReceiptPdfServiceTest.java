package fr.miage.collectivit.salesservice.service.receipt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderItemResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderStoreSummaryResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.notification.ReceiptPdfService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ReceiptPdfService Tests (SLE-21)")
class ReceiptPdfServiceTest {

  private ReceiptPdfService receiptPdfService;

  @BeforeEach
  void setUp() {
    receiptPdfService = new ReceiptPdfService();
  }

  @Test
  @DisplayName("Should successfully generate a valid PDF document with %PDF magic header")
  void shouldGenerateValidPdfDocument() {
    UUID storeUid1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    UUID storeUid2 = UUID.fromString("11111111-1111-1111-1111-111111111112");
    OrderItemResponse item1 =
        new OrderItemResponse(
            UUID.randomUUID(),
            storeUid1,
            "Boulangerie Le Moulin",
            UUID.randomUUID(),
            "Pain au Chocolat",
            new BigDecimal("1.20"),
            3,
            new BigDecimal("3.60"));
    OrderItemResponse item2 =
        new OrderItemResponse(
            UUID.randomUUID(),
            storeUid2,
            "Boucherie Centrale",
            UUID.randomUUID(),
            "Steak Haché Bio",
            new BigDecimal("4.50"),
            2,
            new BigDecimal("9.00"));

    OrderStoreSummaryResponse store1 =
        new OrderStoreSummaryResponse(
            storeUid1, "Boulangerie Le Moulin", new BigDecimal("3.60"), 3, List.of(item1));
    OrderStoreSummaryResponse store2 =
        new OrderStoreSummaryResponse(
            storeUid2, "Boucherie Centrale", new BigDecimal("9.00"), 2, List.of(item2));

    OrderResponse order =
        new OrderResponse(
            UUID.randomUUID(),
            "CMD-CC-20261113-4412",
            "user-123",
            "client@example.com",
            "CLT-849201",
            new BigDecimal("12.60"),
            "EUR",
            "PAID",
            Instant.now().plusSeconds(1800),
            Instant.now(),
            List.of(store1, store2),
            List.of(item1, item2),
            null);

    byte[] pdfBytes = receiptPdfService.generateReceiptPdf(order);

    assertThat(pdfBytes).isNotNull();
    assertThat(pdfBytes.length).isGreaterThan(500);

    // Verify PDF header magic bytes "%PDF-"
    String pdfHeader = new String(pdfBytes, 0, 8, StandardCharsets.US_ASCII);
    assertThat(pdfHeader).startsWith("%PDF-");
  }

  @Test
  @DisplayName("Should throw IllegalArgumentException when order is null")
  void shouldThrowExceptionWhenOrderIsNull() {
    assertThatThrownBy(() -> receiptPdfService.generateReceiptPdf(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Order cannot be null");
  }

  @Test
  @DisplayName("Should include per-store pickupCode in generated PDF when present")
  void shouldIncludePerStorePickupCodeInPdf() throws Exception {
    UUID storeUid = UUID.fromString("11111111-1111-1111-1111-111111111111");
    OrderItemResponse item =
        new OrderItemResponse(
            UUID.randomUUID(),
            storeUid,
            "Boulangerie Le Moulin",
            UUID.randomUUID(),
            "Baguette Tradition",
            new BigDecimal("1.30"),
            2,
            new BigDecimal("2.60"));

    OrderStoreSummaryResponse storeSummary =
        new OrderStoreSummaryResponse(
            storeUid,
            "Boulangerie Le Moulin",
            new BigDecimal("2.60"),
            2,
            List.of(item),
            "READY_FOR_PICKUP",
            Instant.now().plusSeconds(7200),
            "PK77XY",
            Instant.now(),
            null);

    OrderResponse order =
        new OrderResponse(
            UUID.randomUUID(),
            "CMD-CC-20261209-9001",
            "user-123",
            "client@example.com",
            "CLT-849201",
            new BigDecimal("2.60"),
            "EUR",
            "PAID",
            Instant.now().plusSeconds(7200),
            Instant.now(),
            List.of(storeSummary),
            List.of(item),
            null);

    byte[] pdfBytes = receiptPdfService.generateReceiptPdf(order);

    com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(pdfBytes);
    com.lowagie.text.pdf.parser.PdfTextExtractor extractor =
        new com.lowagie.text.pdf.parser.PdfTextExtractor(reader);
    String extractedText = extractor.getTextFromPage(1);
    reader.close();

    assertThat(extractedText).contains("PK77XY");
  }

  @Test
  @DisplayName("Should handle orders with missing optional fields gracefully")
  void shouldHandleOrdersWithMissingFields() {
    OrderResponse minimalOrder =
        new OrderResponse(
            UUID.randomUUID(),
            "CMD-CC-20261113-0001",
            "user-456",
            null, // no email
            null, // no client code
            new BigDecimal("5.00"),
            "EUR",
            "PAID",
            Instant.now().plusSeconds(1800),
            Instant.now(),
            List.of(),
            List.of(),
            null);

    byte[] pdfBytes = receiptPdfService.generateReceiptPdf(minimalOrder);
    assertThat(pdfBytes).isNotNull();
    assertThat(new String(pdfBytes, 0, 8, StandardCharsets.US_ASCII)).startsWith("%PDF-");
  }

  @Test
  @DisplayName("Should compute earned loyalty points using per-store rates from LoyaltyRateClient")
  void shouldComputeEarnedPointsUsingPerStoreLoyaltyRates() {
    UUID store1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    UUID store2 = UUID.fromString("22222222-2222-2222-2222-222222222222");
    var loyaltyRateClient =
        org.mockito.Mockito.mock(
            fr.miage.collectivit.salesservice.domain.port.out.LoyaltyRatePort.class);
    org.mockito.Mockito.when(loyaltyRateClient.getStoreLoyaltyRate(store1))
        .thenReturn(
            new fr.miage.collectivit.salesservice.domain.model.MerchantLoyaltyRate(
                store1, new BigDecimal("2.00"), new BigDecimal("1.0"), true));
    org.mockito.Mockito.when(loyaltyRateClient.getStoreLoyaltyRate(store2))
        .thenReturn(
            fr.miage.collectivit.salesservice.domain.model.MerchantLoyaltyRate.defaultForStore(
                store2));

    ReceiptPdfService customPdfService = new ReceiptPdfService(loyaltyRateClient);
    OrderStoreSummaryResponse s1 =
        new OrderStoreSummaryResponse(store1, "Store 1", new BigDecimal("20.00"), 1, List.of());
    OrderStoreSummaryResponse s2 =
        new OrderStoreSummaryResponse(store2, "Store 2", new BigDecimal("43.60"), 1, List.of());
    OrderResponse order =
        new OrderResponse(
            UUID.randomUUID(),
            "CMD-CC-20261125-POINTS",
            "user-1",
            "client@test.fr",
            "CL95001",
            new BigDecimal("63.60"),
            "EUR",
            "PAID",
            Instant.now().plusSeconds(1800),
            Instant.now(),
            List.of(s1, s2),
            List.of(),
            null);

    BigDecimal earned = customPdfService.computeEarnedPoints(order);
    // Store 1: 20.00 * 1 / 2 = 10.0 pts; Store 2: 43.60 * 1 / 1 -> 43.5 pts (0.5 step floor) ->
    // 53.5 pts
    assertThat(earned).isEqualByComparingTo("53.5");
  }
}
