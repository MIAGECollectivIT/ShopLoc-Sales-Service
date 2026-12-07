package fr.miage.collectivit.salesservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import fr.miage.collectivit.salesservice.client.LoyaltyRateClient;
import fr.miage.collectivit.salesservice.client.StoreClient;
import fr.miage.collectivit.salesservice.dto.CreateOrderItemRequest;
import fr.miage.collectivit.salesservice.dto.OfferEvaluationResult;
import fr.miage.collectivit.salesservice.dto.StoreOfferDto;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OfferEvaluationServiceTest {

  @Mock private StoreClient storeClient;
  @Mock private LoyaltyRateClient loyaltyRateClient;

  @InjectMocks private OfferEvaluationService offerEvaluationService;

  @Test
  @DisplayName("Applies best percentage/fixed discount when minCartAmount is met")
  void appliesBestMonetaryDiscount() {
    UUID storeUid = UUID.randomUUID();
    UUID productUid = UUID.randomUUID();

    CreateOrderItemRequest item =
        new CreateOrderItemRequest(
            storeUid, "Boulangerie", productUid, "Pain", new BigDecimal("10.00"), 3);

    StoreOfferDto smallFixed =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "-2€",
            null,
            "FIXED_DISCOUNT",
            new BigDecimal("2.00"),
            null,
            null,
            null,
            null,
            null,
            new BigDecimal("20.00"),
            null,
            "ALL",
            true,
            null,
            null);

    StoreOfferDto betterPercent =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "-20%",
            null,
            "PERCENTAGE_DISCOUNT",
            new BigDecimal("20.00"),
            null,
            null,
            null,
            null,
            null,
            new BigDecimal("25.00"),
            null,
            "ALL",
            true,
            null,
            null);

    when(storeClient.getActiveOffers(storeUid)).thenReturn(List.of(smallFixed, betterPercent));

    OfferEvaluationResult result = offerEvaluationService.evaluate(List.of(item), "user-1");

    assertThat(result.originalTotal()).isEqualByComparingTo("30.00");
    assertThat(result.totalDiscount()).isEqualByComparingTo("6.00");
    assertThat(result.finalTotal()).isEqualByComparingTo("24.00");
    assertThat(result.appliedOffers()).hasSize(1);
    assertThat(result.appliedOffers().get(0).title()).isEqualTo("-20%");
    verifyNoInteractions(loyaltyRateClient);
  }

  @Test
  @DisplayName("Skips VFP_ONLY offer when customer is not VFP, applies when VFP")
  void checksVfpEligibility() {
    UUID storeUid = UUID.randomUUID();
    UUID productUid = UUID.randomUUID();

    CreateOrderItemRequest item =
        new CreateOrderItemRequest(
            storeUid, "Épicerie", productUid, "Huile", new BigDecimal("20.00"), 1);

    StoreOfferDto vfpOffer =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "-5€ VFP",
            null,
            "FIXED_DISCOUNT",
            new BigDecimal("5.00"),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            "VFP_ONLY",
            true,
            null,
            null);

    when(storeClient.getActiveOffers(storeUid)).thenReturn(List.of(vfpOffer));
    when(loyaltyRateClient.isUserVfp("user-non-vfp")).thenReturn(false);
    when(loyaltyRateClient.isUserVfp("user-vfp")).thenReturn(true);

    OfferEvaluationResult nonVfpResult =
        offerEvaluationService.evaluate(List.of(item), "user-non-vfp");
    assertThat(nonVfpResult.totalDiscount()).isEqualByComparingTo("0.00");
    assertThat(nonVfpResult.appliedOffers()).isEmpty();
    assertThat(nonVfpResult.customerIsVfp()).isFalse();

    OfferEvaluationResult vfpResult = offerEvaluationService.evaluate(List.of(item), "user-vfp");
    assertThat(vfpResult.totalDiscount()).isEqualByComparingTo("5.00");
    assertThat(vfpResult.finalTotal()).isEqualByComparingTo("15.00");
    assertThat(vfpResult.customerIsVfp()).isTrue();
    assertThat(vfpResult.appliedOffers()).hasSize(1);
  }

  @Test
  @DisplayName("Applies FREE_PRODUCT only when minItemsCount is met and stock >= 1")
  void appliesFreeProductOnlyWhenInStock() {
    UUID storeUid = UUID.randomUUID();
    UUID productUid = UUID.randomUUID();
    UUID freeProductUid = UUID.randomUUID();

    CreateOrderItemRequest item =
        new CreateOrderItemRequest(
            storeUid, "Pâtisserie", productUid, "Tartelette", new BigDecimal("4.00"), 3);

    StoreOfferDto freeOfferInStock =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "Brioche offerte dès 3 articles",
            null,
            "FREE_PRODUCT",
            null,
            freeProductUid,
            "Brioche",
            5,
            null,
            null,
            null,
            3,
            "ALL",
            true,
            null,
            null);

    StoreOfferDto freeOfferOutOfStock =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "Macaron offert (rupture)",
            null,
            "FREE_PRODUCT",
            null,
            UUID.randomUUID(),
            "Macaron",
            0,
            null,
            null,
            null,
            2,
            "ALL",
            true,
            null,
            null);

    when(storeClient.getActiveOffers(storeUid))
        .thenReturn(List.of(freeOfferInStock, freeOfferOutOfStock));

    OfferEvaluationResult result = offerEvaluationService.evaluate(List.of(item), "user-1");

    assertThat(result.appliedOffers()).hasSize(1);
    assertThat(result.appliedOffers().get(0).freeProductName()).isEqualTo("Brioche");
    assertThat(result.freeProducts()).hasSize(1);
    assertThat(result.freeProducts().get(0).productUid()).isEqualTo(freeProductUid);
    assertThat(result.freeProducts().get(0).quantity()).isEqualTo(1);
  }

  @Test
  @DisplayName("Applies PERCENTAGE_DISCOUNT only on targetProductUid when specified")
  void appliesPercentageOnlyOnTargetProduct() {
    UUID storeUid = UUID.randomUUID();
    UUID steakUid = UUID.randomUUID();
    UUID entrecoteUid = UUID.randomUUID();

    CreateOrderItemRequest steak =
        new CreateOrderItemRequest(
            storeUid, "Boucherie", steakUid, "Steak haché", new BigDecimal("10.00"), 2);
    CreateOrderItemRequest entrecote =
        new CreateOrderItemRequest(
            storeUid, "Boucherie", entrecoteUid, "Entrecôte", new BigDecimal("20.00"), 1);

    StoreOfferDto steakOffer =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "-25% sur le steak haché",
            null,
            "PERCENTAGE_DISCOUNT",
            new BigDecimal("25.00"),
            null,
            null,
            null,
            steakUid,
            "Steak haché",
            null,
            null,
            "ALL",
            true,
            null,
            null);

    when(storeClient.getActiveOffers(storeUid)).thenReturn(List.of(steakOffer));

    OfferEvaluationResult result =
        offerEvaluationService.evaluate(List.of(steak, entrecote), "user-1");

    assertThat(result.originalTotal()).isEqualByComparingTo("40.00");
    assertThat(result.totalDiscount()).isEqualByComparingTo("5.00");
    assertThat(result.finalTotal()).isEqualByComparingTo("35.00");
    assertThat(result.appliedOffers()).hasSize(1);
    assertThat(result.appliedOffers().get(0).targetProductUid()).isEqualTo(steakUid);
    assertThat(result.appliedOffers().get(0).targetProductName()).isEqualTo("Steak haché");
  }

  @Test
  @DisplayName("Forwards caller Bearer token to LoyaltyRateClient for VFP_ONLY offers")
  void forwardsCallerTokenForVfpOffer() {
    UUID storeUid = UUID.randomUUID();
    UUID productUid = UUID.randomUUID();

    CreateOrderItemRequest item =
        new CreateOrderItemRequest(
            storeUid, "Épicerie", productUid, "Huile", new BigDecimal("20.00"), 1);

    StoreOfferDto vfpOffer =
        new StoreOfferDto(
            UUID.randomUUID(),
            storeUid,
            "-5€ VFP",
            null,
            "FIXED_DISCOUNT",
            new BigDecimal("5.00"),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            "VFP_ONLY",
            true,
            null,
            null);

    when(storeClient.getActiveOffers(storeUid)).thenReturn(List.of(vfpOffer));
    when(loyaltyRateClient.isUserVfp("user-vfp", "raw-caller-jwt")).thenReturn(true);

    OfferEvaluationResult result =
        offerEvaluationService.evaluate(List.of(item), "user-vfp", "raw-caller-jwt");

    assertThat(result.customerIsVfp()).isTrue();
    assertThat(result.totalDiscount()).isEqualByComparingTo("5.00");
    assertThat(result.finalTotal()).isEqualByComparingTo("15.00");
  }
}
