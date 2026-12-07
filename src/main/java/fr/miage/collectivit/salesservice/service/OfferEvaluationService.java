package fr.miage.collectivit.salesservice.service;

import fr.miage.collectivit.salesservice.client.LoyaltyRateClient;
import fr.miage.collectivit.salesservice.client.StoreClient;
import fr.miage.collectivit.salesservice.dto.AppliedOfferDto;
import fr.miage.collectivit.salesservice.dto.CreateOrderItemRequest;
import fr.miage.collectivit.salesservice.dto.OfferEvaluationResult;
import fr.miage.collectivit.salesservice.dto.OfferEvaluationResult.FreeProductGrant;
import fr.miage.collectivit.salesservice.dto.StoreOfferDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Evaluates and applies merchant promotional offers to Click & Collect carts/orders (SLE-61). */
@Service
@RequiredArgsConstructor
@SuppressWarnings({"PMD.LawOfDemeter", "PMD.TooManyMethods"})
public class OfferEvaluationService {

  private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
  private static final String TYPE_PERCENTAGE = "PERCENTAGE_DISCOUNT";
  private static final String TYPE_FIXED = "FIXED_DISCOUNT";
  private static final String TYPE_FREE_PRODUCT = "FREE_PRODUCT";
  private static final String PROFILE_VFP_ONLY = "VFP_ONLY";

  private final StoreClient storeClient;
  private final LoyaltyRateClient loyaltyRateClient;

  public OfferEvaluationResult evaluate(List<CreateOrderItemRequest> items, String customerId) {
    return evaluate(items, customerId, null);
  }

  public OfferEvaluationResult evaluate(
      List<CreateOrderItemRequest> items, String customerId, String callerBearerToken) {
    if (items == null || items.isEmpty()) {
      return emptyResult();
    }

    Map<UUID, StoreCartSummary> byStore = groupByStore(items);
    BigDecimal originalTotal = computeOriginalTotal(byStore);
    Map<UUID, List<StoreOfferDto>> offersByStore = fetchOffersByStore(byStore);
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

    return new OfferEvaluationResult(
        originalTotal,
        totalDiscount,
        finalTotal,
        isVfp,
        acc.getAppliedOffers(),
        acc.getFreeProducts());
  }

  private OfferEvaluationResult emptyResult() {
    return new OfferEvaluationResult(
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
  }

  private BigDecimal computeOriginalTotal(Map<UUID, StoreCartSummary> byStore) {
    return byStore.values().stream()
        .map(StoreCartSummary::subtotal)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2, RoundingMode.HALF_UP);
  }

  private Map<UUID, List<StoreOfferDto>> fetchOffersByStore(Map<UUID, StoreCartSummary> byStore) {
    Map<UUID, List<StoreOfferDto>> offersByStore = new LinkedHashMap<>();
    for (UUID storeUid : byStore.keySet()) {
      offersByStore.put(storeUid, storeClient.getActiveOffers(storeUid));
    }
    return offersByStore;
  }

  private boolean hasAnyVfpOffer(Map<UUID, List<StoreOfferDto>> offersByStore) {
    return offersByStore.values().stream()
        .flatMap(List::stream)
        .anyMatch(o -> PROFILE_VFP_ONLY.equalsIgnoreCase(o.targetProfile()));
  }

  private boolean resolveCustomerVfpStatus(String customerId, String callerBearerToken) {
    if (callerBearerToken != null && !callerBearerToken.isBlank()) {
      return loyaltyRateClient.isUserVfp(customerId, callerBearerToken);
    }
    return loyaltyRateClient.isUserVfp(customerId);
  }

  private void evaluateStoreOffers(
      UUID storeUid,
      StoreCartSummary summary,
      List<StoreOfferDto> storeOffers,
      boolean isVfp,
      Instant now,
      EvaluationAccumulator acc) {
    BestDiscount bestDiscount = null;
    for (StoreOfferDto offer : storeOffers) {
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
      UUID storeUid, StoreCartSummary summary, StoreOfferDto offer, EvaluationAccumulator acc) {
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
      StoreOfferDto offer, StoreCartSummary summary, BestDiscount currentBest) {
    BigDecimal candidateDiscount = computeMonetaryDiscount(offer, summary);
    if (candidateDiscount.compareTo(BigDecimal.ZERO) <= 0) {
      return currentBest;
    }
    if (currentBest == null || candidateDiscount.compareTo(currentBest.amount()) > 0) {
      return new BestDiscount(offer, candidateDiscount);
    }
    return currentBest;
  }

  private Map<UUID, StoreCartSummary> groupByStore(List<CreateOrderItemRequest> items) {
    Map<UUID, StoreCartSummary> grouped = new LinkedHashMap<>();
    for (CreateOrderItemRequest item : items) {
      BigDecimal lineTotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
      grouped.compute(
          item.storeUid(), (uid, existing) -> mergeStoreCartSummary(existing, item, lineTotal));
    }
    return grouped;
  }

  private StoreCartSummary mergeStoreCartSummary(
      StoreCartSummary existing, CreateOrderItemRequest item, BigDecimal lineTotal) {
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
      StoreOfferDto offer, StoreCartSummary summary, boolean isVfp, Instant now) {
    return offer != null
        && offer.active()
        && isWithinSchedule(offer, now)
        && matchesProfile(offer, isVfp)
        && meetsThresholds(offer, summary);
  }

  private boolean isWithinSchedule(StoreOfferDto offer, Instant now) {
    boolean afterStart = offer.startsAt() == null || !now.isBefore(offer.startsAt());
    boolean beforeEnd = offer.endsAt() == null || !now.isAfter(offer.endsAt());
    return afterStart && beforeEnd;
  }

  private boolean matchesProfile(StoreOfferDto offer, boolean isVfp) {
    return !PROFILE_VFP_ONLY.equalsIgnoreCase(offer.targetProfile()) || isVfp;
  }

  private boolean meetsThresholds(StoreOfferDto offer, StoreCartSummary summary) {
    boolean meetsAmount =
        offer.minCartAmount() == null || summary.subtotal().compareTo(offer.minCartAmount()) >= 0;
    boolean meetsCount =
        offer.minItemsCount() == null || summary.totalQuantity() >= offer.minItemsCount();
    return meetsAmount && meetsCount;
  }

  private BigDecimal computeMonetaryDiscount(StoreOfferDto offer, StoreCartSummary summary) {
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

  private record BestDiscount(StoreOfferDto offer, BigDecimal amount) {}

  private static final class EvaluationAccumulator {
    private BigDecimal totalDiscount = BigDecimal.ZERO;
    private final List<AppliedOfferDto> appliedOffers = new ArrayList<>();
    private final List<FreeProductGrant> freeProducts = new ArrayList<>();

    void addMonetaryDiscount(UUID storeUid, StoreOfferDto offer, BigDecimal amount) {
      totalDiscount = totalDiscount.add(amount);
      appliedOffers.add(
          new AppliedOfferDto(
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

    void addFreeProduct(UUID storeUid, String storeName, StoreOfferDto offer, String productName) {
      appliedOffers.add(
          new AppliedOfferDto(
              offer.uid(),
              storeUid,
              offer.title(),
              TYPE_FREE_PRODUCT,
              BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
              offer.freeProductUid(),
              productName));
      freeProducts.add(
          new FreeProductGrant(storeUid, storeName, offer.freeProductUid(), productName, 1));
    }

    BigDecimal getTotalDiscount() {
      return totalDiscount;
    }

    List<AppliedOfferDto> getAppliedOffers() {
      return appliedOffers;
    }

    List<FreeProductGrant> getFreeProducts() {
      return freeProducts;
    }
  }
}
