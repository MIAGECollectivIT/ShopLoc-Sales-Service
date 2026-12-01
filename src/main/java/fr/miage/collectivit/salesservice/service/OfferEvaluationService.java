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
@SuppressWarnings("PMD.LawOfDemeter")
public class OfferEvaluationService {

  private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
  private static final String TYPE_PERCENTAGE = "PERCENTAGE_DISCOUNT";
  private static final String TYPE_FIXED = "FIXED_DISCOUNT";
  private static final String TYPE_FREE_PRODUCT = "FREE_PRODUCT";
  private static final String PROFILE_VFP_ONLY = "VFP_ONLY";

  private final StoreClient storeClient;
  private final LoyaltyRateClient loyaltyRateClient;

  public OfferEvaluationResult evaluate(List<CreateOrderItemRequest> items, String customerId) {
    if (items == null || items.isEmpty()) {
      return new OfferEvaluationResult(
          BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of());
    }

    Map<UUID, StoreCartSummary> byStore = groupByStore(items);
    BigDecimal originalTotal =
        byStore.values().stream()
            .map(StoreCartSummary::subtotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

    Map<UUID, List<StoreOfferDto>> offersByStore = new LinkedHashMap<>();
    boolean anyVfpOffer = false;
    for (UUID storeUid : byStore.keySet()) {
      List<StoreOfferDto> storeOffers = storeClient.getActiveOffers(storeUid);
      offersByStore.put(storeUid, storeOffers);
      if (storeOffers.stream().anyMatch(o -> PROFILE_VFP_ONLY.equalsIgnoreCase(o.targetProfile()))) {
        anyVfpOffer = true;
      }
    }

    boolean isVfp = anyVfpOffer && loyaltyRateClient.isUserVfp(customerId);
    Instant now = Instant.now();

    BigDecimal totalDiscount = BigDecimal.ZERO;
    List<AppliedOfferDto> appliedOffers = new ArrayList<>();
    List<FreeProductGrant> freeProducts = new ArrayList<>();

    for (Map.Entry<UUID, StoreCartSummary> entry : byStore.entrySet()) {
      UUID storeUid = entry.getKey();
      StoreCartSummary summary = entry.getValue();
      List<StoreOfferDto> storeOffers = offersByStore.getOrDefault(storeUid, List.of());

      BestDiscount bestDiscount = null;
      for (StoreOfferDto offer : storeOffers) {
        if (!isEligible(offer, summary, isVfp, now)) {
          continue;
        }
        if (TYPE_FREE_PRODUCT.equalsIgnoreCase(offer.offerType())) {
          if (offer.freeProductUid() != null
              && offer.freeProductStock() != null
              && offer.freeProductStock() >= 1) {
            String productName =
                offer.freeProductName() != null ? offer.freeProductName() : "Article offert";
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
                new FreeProductGrant(
                    storeUid, summary.storeName(), offer.freeProductUid(), productName, 1));
          }
          continue;
        }

        BigDecimal candidateDiscount = computeMonetaryDiscount(offer, summary);
        if (candidateDiscount.compareTo(BigDecimal.ZERO) > 0
            && (bestDiscount == null || candidateDiscount.compareTo(bestDiscount.amount()) > 0)) {
          bestDiscount = new BestDiscount(offer, candidateDiscount);
        }
      }

      if (bestDiscount != null) {
        totalDiscount = totalDiscount.add(bestDiscount.amount());
        appliedOffers.add(
            new AppliedOfferDto(
                bestDiscount.offer().uid(),
                storeUid,
                bestDiscount.offer().title(),
                bestDiscount.offer().offerType(),
                bestDiscount.amount(),
                null,
                null));
      }
    }

    totalDiscount = totalDiscount.setScale(2, RoundingMode.HALF_UP);
    BigDecimal finalTotal =
        originalTotal.subtract(totalDiscount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

    return new OfferEvaluationResult(
        originalTotal, totalDiscount, finalTotal, isVfp, appliedOffers, freeProducts);
  }

  private Map<UUID, StoreCartSummary> groupByStore(List<CreateOrderItemRequest> items) {
    Map<UUID, StoreCartSummary> grouped = new LinkedHashMap<>();
    for (CreateOrderItemRequest item : items) {
      BigDecimal lineTotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
      grouped.compute(
          item.storeUid(),
          (uid, existing) -> {
            if (existing == null) {
              Map<UUID, BigDecimal> productSubtotals = new LinkedHashMap<>();
              productSubtotals.put(item.productUid(), lineTotal);
              return new StoreCartSummary(
                  item.storeName(), lineTotal, item.quantity(), productSubtotals);
            }
            existing
                .productSubtotals()
                .merge(item.productUid(), lineTotal, BigDecimal::add);
            return new StoreCartSummary(
                existing.storeName() != null ? existing.storeName() : item.storeName(),
                existing.subtotal().add(lineTotal),
                existing.totalQuantity() + item.quantity(),
                existing.productSubtotals());
          });
    }
    return grouped;
  }

  private boolean isEligible(
      StoreOfferDto offer, StoreCartSummary summary, boolean isVfp, Instant now) {
    if (offer == null || !offer.active()) {
      return false;
    }
    if (offer.startsAt() != null && now.isBefore(offer.startsAt())) {
      return false;
    }
    if (offer.endsAt() != null && now.isAfter(offer.endsAt())) {
      return false;
    }
    if (PROFILE_VFP_ONLY.equalsIgnoreCase(offer.targetProfile()) && !isVfp) {
      return false;
    }
    if (offer.minCartAmount() != null && summary.subtotal().compareTo(offer.minCartAmount()) < 0) {
      return false;
    }
    return offer.minItemsCount() == null || summary.totalQuantity() >= offer.minItemsCount();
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
          eligibleBase
              .multiply(offer.discountValue())
              .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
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
}

