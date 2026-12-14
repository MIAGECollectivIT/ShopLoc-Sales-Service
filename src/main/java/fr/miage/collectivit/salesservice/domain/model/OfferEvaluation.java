package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Pure domain result of evaluating store promotional offers for a cart/order. */
public record OfferEvaluation(
    BigDecimal originalTotal,
    BigDecimal totalDiscount,
    BigDecimal finalTotal,
    boolean customerIsVfp,
    List<AppliedOffer> appliedOffers,
    List<FreeProductGrant> freeProducts) {

  public record OfferItemInput(
      UUID storeUid, String storeName, UUID productUid, BigDecimal unitPrice, int quantity) {}

  public record FreeProductGrant(
      UUID storeUid, String storeName, UUID productUid, String productName, int quantity) {}
}
