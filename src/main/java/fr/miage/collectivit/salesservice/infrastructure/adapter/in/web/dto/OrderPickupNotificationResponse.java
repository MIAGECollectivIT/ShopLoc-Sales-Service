package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "In-app pickup notification for a Click & Collect customer")
@SuppressWarnings("PMD.ExcessiveParameterList")
public record OrderPickupNotificationResponse(
    @Schema(description = "Notification unique UUID") UUID uid,
    @Schema(description = "Associated order reference") String orderReference,
    @Schema(description = "Store public UUID") UUID storeUid,
    @Schema(description = "Store display name") String storeName,
    @Schema(description = "Notification category", example = "ORDER_READY") String notificationType,
    @Schema(description = "Short notification title") String title,
    @Schema(description = "Detailed message including pickup deadline") String message,
    @Schema(description = "Pickup deadline timestamp") Instant pickupDeadline,
    @Schema(description = "Whether the notification has been marked as read") boolean read,
    @Schema(description = "Read timestamp if read") Instant readAt,
    @Schema(description = "Creation timestamp") Instant createdAt) {

  public static OrderPickupNotificationResponse fromDomain(OrderPickupNotification notif) {
    return new OrderPickupNotificationResponse(
        notif.getUid(),
        notif.getOrderReference(),
        notif.getStoreUid(),
        notif.getStoreName(),
        notif.getNotificationType(),
        notif.getTitle(),
        notif.getMessage(),
        notif.getPickupDeadline(),
        notif.getReadAt() != null,
        notif.getReadAt(),
        notif.getCreatedAt());
  }
}
