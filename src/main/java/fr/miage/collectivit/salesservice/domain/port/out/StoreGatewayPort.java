package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.OrderItinerary;
import fr.miage.collectivit.salesservice.domain.model.StoreOffer;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface StoreGatewayPort {

  void updateStock(UUID storeUid, UUID productUid, int quantityDelta);

  Optional<BigDecimal> getProductPrice(UUID storeUid, UUID productUid);

  Set<UUID> getMerchantStoreUids(String rawBearerToken);

  Optional<String> getStoreAddress(UUID storeUid);

  List<StoreOffer> getActiveOffers(UUID storeUid);

  default OrderItinerary optimizeItinerary(ItineraryRequest request) {
    throw new UnsupportedOperationException("Itinerary optimization is not configured");
  }

  record ItineraryRequest(
      List<UUID> storeUids,
      Double originLatitude,
      Double originLongitude,
      String originAddress,
      String transportMode,
      Instant departureTime) {}
}
