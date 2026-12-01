package fr.miage.collectivit.salesservice.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Result of evaluating store promotional offers for a Click & Collect cart (SLE-61). */
public record OfferEvaluationResult(
    BigDecimal originalTotal,
    BigDecimal totalDiscount,
    BigDecimal finalTotal,
    boolean customerIsVfp,
    List<AppliedOfferDto> appliedOffers,
    List<FreeProductGrant> freeProducts) {

  public record FreeProductGrant(
      UUID storeUid, String storeName, UUID productUid, String productName, int quantity) {}
}

