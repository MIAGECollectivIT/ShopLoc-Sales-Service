package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.dto.OrderPickupNotificationResponse;
import fr.miage.collectivit.salesservice.model.Order;
import fr.miage.collectivit.salesservice.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.repository.OrderPickupNotificationRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dedicated service managing customer in-app Click & Collect pickup notifications (SRP — SLE-52 /
 * SLE-280).
 */
@Service
@RequiredArgsConstructor
@SuppressWarnings("PMD.LawOfDemeter")
public class OrderPickupNotificationService {

  public static final String NOTIF_TYPE_ORDER_READY = "ORDER_READY";
  public static final String NOTIF_TYPE_DEADLINE_UPDATED = "DEADLINE_UPDATED";

  private static final DateTimeFormatter SHORT_DEADLINE_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm", Locale.FRENCH)
          .withZone(ZoneId.of("Europe/Paris"));

  private final OrderPickupNotificationRepository notificationRepository;

  @Transactional
  public void recordCustomerNotification(
      Order order,
      UUID storeUid,
      String storeName,
      Instant pickupDeadline,
      boolean isDeadlineUpdate) {
    String customerId = order.getCustomerId();
    if (customerId == null || customerId.isBlank()) {
      return;
    }

    String formattedDeadline = SHORT_DEADLINE_FORMATTER.format(pickupDeadline);
    String type = isDeadlineUpdate ? NOTIF_TYPE_DEADLINE_UPDATED : NOTIF_TYPE_ORDER_READY;
    String title = buildNotificationTitle(storeName, isDeadlineUpdate);
    String message =
        buildNotificationMessage(
            order.getOrderReference(), storeName, formattedDeadline, isDeadlineUpdate);

    notificationRepository.save(
        OrderPickupNotification.builder()
            .uid(UUID.randomUUID())
            .customerId(customerId.trim())
            .orderReference(order.getOrderReference())
            .storeUid(storeUid)
            .storeName(storeName)
            .notificationType(type)
            .title(title)
            .message(message)
            .pickupDeadline(pickupDeadline)
            .createdAt(Instant.now())
            .build());
  }

  @Transactional(readOnly = true)
  public List<OrderPickupNotificationResponse> getCustomerNotifications(String customerId) {
    if (customerId == null || customerId.isBlank()) {
      return List.of();
    }
    return notificationRepository
        .findTop30ByCustomerIdOrderByCreatedAtDesc(customerId.trim())
        .stream()
        .map(this::mapNotification)
        .toList();
  }

  @Transactional
  public OrderPickupNotificationResponse markNotificationRead(
      String customerId, UUID notificationUid) {
    if (customerId == null || customerId.isBlank()) {
      throw new ForbiddenException("Authentification requise.");
    }
    OrderPickupNotification notif =
        notificationRepository
            .findByUid(notificationUid)
            .orElseThrow(() -> new OrderNotFoundException("Notification introuvable."));

    if (!customerId.trim().equals(notif.getCustomerId())) {
      throw new ForbiddenException(
          "Accès refusé : vous ne pouvez modifier que vos propres notifications.");
    }
    if (notif.getReadAt() == null) {
      notif.setReadAt(Instant.now());
      notif = notificationRepository.save(notif);
    }
    return mapNotification(notif);
  }

  @Transactional
  public int markAllNotificationsRead(String customerId) {
    if (customerId == null || customerId.isBlank()) {
      return 0;
    }
    return notificationRepository.markAllAsReadByCustomerId(customerId.trim(), Instant.now());
  }

  private static String buildNotificationTitle(String storeName, boolean isDeadlineUpdate) {
    return isDeadlineUpdate
        ? "Nouveau délai de retrait — " + storeName
        : "Commande prête chez " + storeName + " !";
  }

  private static String buildNotificationMessage(
      String orderReference, String storeName, String formattedDeadline, boolean isDeadlineUpdate) {
    if (isDeadlineUpdate) {
      return "Le délai limite de retrait de votre commande "
          + orderReference
          + " chez "
          + storeName
          + " est fixé au "
          + formattedDeadline
          + ".";
    }
    return "Votre commande "
        + orderReference
        + " est prête chez "
        + storeName
        + ". À retirer avant le "
        + formattedDeadline
        + ".";
  }

  private OrderPickupNotificationResponse mapNotification(OrderPickupNotification notif) {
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
