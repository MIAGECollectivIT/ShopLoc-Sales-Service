package fr.miage.collectivit.salesservice.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain model representing an optimized Click & Collect multi-store itinerary. */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record OrderItinerary(
    Origin origin,
    Step destination,
    List<Step> orderedSteps,
    double totalDistanceKm,
    int estimatedDurationMinutes,
    String transportMode,
    String googleMapsUrl,
    boolean waypointsTruncated,
    List<String> warnings) {

  public record Origin(String address, Double latitude, Double longitude, boolean customOrigin) {}

  public record Step(
      int stepNumber,
      UUID storeUid,
      String storeName,
      String address,
      Double latitude,
      Double longitude,
      double distanceFromPreviousKm,
      int travelTimeMinutes,
      Instant estimatedArrivalTime,
      boolean isOpenAtArrival,
      boolean isClosedAllDay,
      boolean isSameLocationAsPrevious,
      String scheduleInfo,
      String warningAlert) {}
}
