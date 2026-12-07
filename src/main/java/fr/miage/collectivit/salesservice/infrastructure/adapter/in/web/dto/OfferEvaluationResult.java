package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation;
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

  public static OfferEvaluationResult fromDomain(OfferEvaluation domain) {
    if (domain == null) {
      return new OfferEvaluationResult(
          BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
    }
    List<AppliedOfferDto> offers =
        domain.appliedOffers().stream()
            .map(
                o ->
                    new AppliedOfferDto(
                        o.offerUid(),
                        o.storeUid(),
                        o.title(),
                        o.offerType(),
                        o.discountAmount(),
                        o.freeProductUid(),
                        o.freeProductName(),
                        o.targetProductUid(),
                        o.targetProductName()))
            .toList();
    List<FreeProductGrant> grants =
        domain.freeProducts().stream()
            .map(
                g ->
                    new FreeProductGrant(
                        g.storeUid(), g.storeName(), g.productUid(), g.productName(), g.quantity()))
            .toList();
    return new OfferEvaluationResult(
        domain.originalTotal(),
        domain.totalDiscount(),
        domain.finalTotal(),
        domain.customerIsVfp(),
        offers,
        grants);
  }
}
