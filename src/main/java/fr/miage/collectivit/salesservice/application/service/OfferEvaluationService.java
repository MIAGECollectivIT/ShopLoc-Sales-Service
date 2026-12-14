package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.AppliedOffer;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation.FreeProductGrant;
import fr.miage.collectivit.salesservice.domain.model.OfferEvaluation.OfferItemInput;
import fr.miage.collectivit.salesservice.domain.model.StoreOffer;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyRatePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/** Evaluates and applies merchant promotional offers to Click & Collect carts/orders (SLE-61). */
@RequiredArgsConstructor
@SuppressWarnings({"PMD.LawOfDemeter", "PMD.TooManyMethods"})
public class OfferEvaluationService {

  private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
  private static final String TYPE_PERCENTAGE = "PERCENTAGE_DISCOUNT";
  private static final String TYPE_FIXED = "FIXED_DISCOUNT";
  private static final String TYPE_FREE_PRODUCT = "FREE_PRODUCT";
  private static final String PROFILE_VFP_ONLY = "VFP_ONLY";

  private final StoreGatewayPort storeGatewayPort;
  private final LoyaltyRatePort loyaltyRatePort;

  public OfferEvaluation evaluate(List<OfferItemInput> items, String customerId) {
    return evaluate(items, customerId, null);
  }

  public OfferEvaluation evaluate(
      List<OfferItemInput> items, String customerId, String callerBearerToken) {
    if (items == null || items.isEmpty()) {
      return emptyResult();
    }

    Map<UUID, StoreCartSummary> byStore = groupByStore(items);
    BigDecimal originalTotal = computeOriginalTotal(byStore);
    Map<UUID, List<StoreOffer>> offersByStore = fetchOffersByStore(byStore);
    boolean isVfp =
        hasAnyVfpOffer(offersByStore) && resolveCustomerVfpStatus(customerId, callerBearerToken);
    Instant now = Instant.now();

    EvaluationAccumulator acc = new EvaluationAccumulator();
    for (Map.Entry<UUID, StoreCartSummary> entry : byStore.entrySet()) {
      evaluateStoreOffers(
          entry.getKey(),
          entry.getValue(),
          offersByStore.getOrDefault(entry.getKey(), List.of()),
          isVfp,
          now,
          acc);
    }

    BigDecimal totalDiscount = acc.getTotalDiscount().setScale(2, RoundingMode.HALF_UP);
    BigDecimal finalTotal =
        originalTotal
            .subtract(totalDiscount)
            .max(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP);

    return new OfferEvaluation(
        originalTotal,
        totalDiscount,
        finalTotal,
        isVfp,
        acc.getAppliedOffers(),
        acc.getFreeProducts());
  }

  private OfferEvaluation emptyResult() {
    return new OfferEvaluation(
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
  }

  private BigDecimal computeOriginalTotal(Map<UUID, StoreCartSummary> byStore) {
    return byStore.values().stream()
        .map(StoreCartSummary::subtotal)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2, RoundingMode.HALF_UP);
  }

  private Map<UUID, List<StoreOffer>> fetchOffersByStore(Map<UUID, StoreCartSummary> byStore) {
    Map<UUID, List<StoreOffer>> offersByStore = new LinkedHashMap<>();
    for (UUID storeUid : byStore.keySet()) {
      offersByStore.put(storeUid, storeGatewayPort.getActiveOffers(storeUid));
    }
    return offersByStore;
  }

  private boolean hasAnyVfpOffer(Map<UUID, List<StoreOffer>> offersByStore) {
    return offersByStore.values().stream()
        .flatMap(List::stream)
        .anyMatch(o -> PROFILE_VFP_ONLY.equalsIgnoreCase(o.targetProfile()));
  }

  private boolean resolveCustomerVfpStatus(String customerId, String callerBearerToken) {
    if (callerBearerToken != null && !callerBearerToken.isBlank()) {
      return loyaltyRatePort.isUserVfp(customerId, callerBearerToken);
    }
    return loyaltyRatePort.isUserVfp(customerId);
  }

  private void evaluateStoreOffers(
      UUID storeUid,
      StoreCartSummary summary,
      List<StoreOffer> storeOffers,
      boolean isVfp,
      Instant now,
      EvaluationAccumulator acc) {
    BestDiscount bestDiscount = null;
    for (StoreOffer offer : storeOffers) {
      if (!isEligible(offer, summary, isVfp, now)) {
        continue;
      }
      if (TYPE_FREE_PRODUCT.equalsIgnoreCase(offer.offerType())) {
        tryApplyFreeProduct(storeUid, summary, offer, acc);
        continue;
      }
      bestDiscount = pickBetterDiscount(offer, summary, bestDiscount);
    }

    if (bestDiscount != null) {
      acc.addMonetaryDiscount(storeUid, bestDiscount.offer(), bestDiscount.amount());
    }
  }

  private void tryApplyFreeProduct(
      UUID storeUid, StoreCartSummary summary, StoreOffer offer, EvaluationAccumulator acc) {
    if (offer.freeProductUid() == null
        || offer.freeProductStock() == null
        || offer.freeProductStock() < 1) {
      return;
    }
    String productName =
        offer.freeProductName() != null ? offer.freeProductName() : "Article offert";
    acc.addFreeProduct(storeUid, summary.storeName(), offer, productName);
  }

  private BestDiscount pickBetterDiscount(
      StoreOffer offer, StoreCartSummary summary, BestDiscount currentBest) {
    BigDecimal candidateDiscount = computeMonetaryDiscount(offer, summary);
    if (candidateDiscount.compareTo(BigDecimal.ZERO) <= 0) {
      return currentBest;
    }
    if (currentBest == null || candidateDiscount.compareTo(currentBest.amount()) > 0) {
      return new BestDiscount(offer, candidateDiscount);
    }
    return currentBest;
  }

  private Map<UUID, StoreCartSummary> groupByStore(List<OfferItemInput> items) {
    Map<UUID, StoreCartSummary> grouped = new LinkedHashMap<>();
    for (OfferItemInput item : items) {
      BigDecimal lineTotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
      grouped.compute(
          item.storeUid(), (uid, existing) -> mergeStoreCartSummary(existing, item, lineTotal));
    }
    return grouped;
  }

  private StoreCartSummary mergeStoreCartSummary(
      StoreCartSummary existing, OfferItemInput item, BigDecimal lineTotal) {
    if (existing == null) {
      Map<UUID, BigDecimal> productSubtotals = new LinkedHashMap<>();
      productSubtotals.put(item.productUid(), lineTotal);
      return new StoreCartSummary(item.storeName(), lineTotal, item.quantity(), productSubtotals);
    }
    existing.productSubtotals().merge(item.productUid(), lineTotal, BigDecimal::add);
    return new StoreCartSummary(
        existing.storeName() != null ? existing.storeName() : item.storeName(),
        existing.subtotal().add(lineTotal),
        existing.totalQuantity() + item.quantity(),
        existing.productSubtotals());
  }

  private boolean isEligible(
      StoreOffer offer, StoreCartSummary summary, boolean isVfp, Instant now) {
    return offer != null
        && offer.active()
        && isWithinSchedule(offer, now)
        && matchesProfile(offer, isVfp)
        && meetsThresholds(offer, summary);
  }

  private boolean isWithinSchedule(StoreOffer offer, Instant now) {
    boolean afterStart = offer.startsAt() == null || !now.isBefore(offer.startsAt());
    boolean beforeEnd = offer.endsAt() == null || !now.isAfter(offer.endsAt());
    return afterStart && beforeEnd;
  }

  private boolean matchesProfile(StoreOffer offer, boolean isVfp) {
    return !PROFILE_VFP_ONLY.equalsIgnoreCase(offer.targetProfile()) || isVfp;
  }

  private boolean meetsThresholds(StoreOffer offer, StoreCartSummary summary) {
    boolean meetsAmount =
        offer.minCartAmount() == null || summary.subtotal().compareTo(offer.minCartAmount()) >= 0;
    boolean meetsCount =
        offer.minItemsCount() == null || summary.totalQuantity() >= offer.minItemsCount();
    return meetsAmount && meetsCount;
  }

  private BigDecimal computeMonetaryDiscount(StoreOffer offer, StoreCartSummary summary) {
    if (offer.discountValue() == null || offer.discountValue().compareTo(BigDecimal.ZERO) <= 0) {
      return BigDecimal.ZERO;
    }
    BigDecimal eligibleBase =
        offer.targetProductUid() != null
            ? summary.productSubtotals().getOrDefault(offer.targetProductUid(), BigDecimal.ZERO)
            : summary.subtotal();
    if (eligibleBase.compareTo(BigDecimal.ZERO) <= 0) {
      return BigDecimal.ZERO;
    }
    BigDecimal rawDiscount;
    if (TYPE_PERCENTAGE.equalsIgnoreCase(offer.offerType())) {
      rawDiscount =
          eligibleBase.multiply(offer.discountValue()).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
    } else if (TYPE_FIXED.equalsIgnoreCase(offer.offerType())) {
      rawDiscount = offer.discountValue().setScale(2, RoundingMode.HALF_UP);
    } else {
      return BigDecimal.ZERO;
    }
    return rawDiscount.min(eligibleBase).max(BigDecimal.ZERO);
  }

  private record StoreCartSummary(
      String storeName,
      BigDecimal subtotal,
      int totalQuantity,
      Map<UUID, BigDecimal> productSubtotals) {}

  private record BestDiscount(StoreOffer offer, BigDecimal amount) {}

  private static final class EvaluationAccumulator {
    private BigDecimal totalDiscount = BigDecimal.ZERO;
    private final List<AppliedOffer> appliedOffers = new ArrayList<>();
    private final List<FreeProductGrant> freeProducts = new ArrayList<>();

    void addMonetaryDiscount(UUID storeUid, StoreOffer offer, BigDecimal amount) {
      totalDiscount = totalDiscount.add(amount);
      appliedOffers.add(
          new AppliedOffer(
              offer.uid(),
              storeUid,
              offer.title(),
              offer.offerType(),
              amount,
              null,
              null,
              offer.targetProductUid(),
              offer.targetProductName()));
    }

    void addFreeProduct(UUID storeUid, String storeName, StoreOffer offer, String productName) {
      appliedOffers.add(
          new AppliedOffer(
              offer.uid(),
              storeUid,
              offer.title(),
              TYPE_FREE_PRODUCT,
              BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
              offer.freeProductUid(),
              productName,
              null,
              null));
      freeProducts.add(
          new FreeProductGrant(storeUid, storeName, offer.freeProductUid(), productName, 1));
    }

    BigDecimal getTotalDiscount() {
      return totalDiscount;
    }

    List<AppliedOffer> getAppliedOffers() {
      return appliedOffers;
    }

    List<FreeProductGrant> getFreeProducts() {
      return freeProducts;
    }
  }
}
