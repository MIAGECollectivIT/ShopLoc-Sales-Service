package fr.miage.collectivit.salesservice.infrastructure.adapter.out.rest;

import fr.miage.collectivit.salesservice.domain.model.OrderItinerary;
import fr.miage.collectivit.salesservice.domain.model.StoreOffer;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.StoreOfferDto;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.ItineraryOriginResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.ItineraryStepResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.OptimizeItineraryRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.OptimizeItineraryResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.itinerary.TransportMode;
import fr.miage.collectivit.salesservice.infrastructure.client.StoreClient;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StoreGatewayRestAdapter implements StoreGatewayPort {

  private final StoreClient storeClient;

  @Override
  public void updateStock(UUID storeUid, UUID productUid, int quantityDelta) {
    storeClient.updateStock(storeUid, productUid, quantityDelta);
  }

  @Override
  public Optional<BigDecimal> getProductPrice(UUID storeUid, UUID productUid) {
    return storeClient.getProductPrice(storeUid, productUid);
  }

  @Override
  public Set<UUID> getMerchantStoreUids(String rawBearerToken) {
    return storeClient.getMerchantStoreUids(rawBearerToken);
  }

  @Override
  public Optional<String> getStoreAddress(UUID storeUid) {
    return storeClient.getStoreAddress(storeUid);
  }

  @Override
  public List<StoreOffer> getActiveOffers(UUID storeUid) {
    return storeClient.getActiveOffers(storeUid).stream().map(this::toDomainOffer).toList();
  }

  @Override
  public OrderItinerary optimizeItinerary(ItineraryRequest request) {
    TransportMode mode =
        request.transportMode() != null
            ? TransportMode.valueOf(request.transportMode())
            : TransportMode.DRIVING;
    OptimizeItineraryRequest clientRequest =
        new OptimizeItineraryRequest(
            request.storeUids(),
            request.originLatitude(),
            request.originLongitude(),
            request.originAddress(),
            mode,
            request.departureTime());
    OptimizeItineraryResponse resp = storeClient.optimizeItinerary(clientRequest);
    if (resp == null) {
      return null;
    }
    return new OrderItinerary(
        toDomainOrigin(resp.origin()),
        toDomainStep(resp.destination()),
        resp.orderedSteps() == null
            ? List.of()
            : resp.orderedSteps().stream().map(this::toDomainStep).toList(),
        resp.totalDistanceKm(),
        resp.estimatedDurationMinutes(),
        resp.transportMode() != null ? resp.transportMode().name() : null,
        resp.googleMapsUrl(),
        resp.waypointsTruncated(),
        resp.warnings());
  }

  private OrderItinerary.Origin toDomainOrigin(ItineraryOriginResponse o) {
    if (o == null) {
      return null;
    }
    return new OrderItinerary.Origin(o.address(), o.latitude(), o.longitude(), o.customOrigin());
  }

  private OrderItinerary.Step toDomainStep(ItineraryStepResponse s) {
    if (s == null) {
      return null;
    }
    return new OrderItinerary.Step(
        s.stepNumber(),
        s.storeUid(),
        s.storeName(),
        s.address(),
        s.latitude(),
        s.longitude(),
        s.distanceFromPreviousKm(),
        s.travelTimeMinutes(),
        s.estimatedArrivalTime(),
        s.isOpenAtArrival(),
        s.isClosedAllDay(),
        s.isSameLocationAsPrevious(),
        s.scheduleInfo(),
        s.warningAlert());
  }

  private StoreOffer toDomainOffer(StoreOfferDto dto) {
    return new StoreOffer(
        dto.uid(),
        dto.storeUid(),
        dto.title(),
        dto.description(),
        dto.offerType(),
        dto.discountValue(),
        dto.freeProductUid(),
        dto.freeProductName(),
        dto.freeProductStock(),
        dto.targetProductUid(),
        dto.targetProductName(),
        dto.minCartAmount(),
        dto.minItemsCount(),
        dto.targetProfile(),
        dto.active(),
        dto.startsAt(),
        dto.endsAt());
  }
}
