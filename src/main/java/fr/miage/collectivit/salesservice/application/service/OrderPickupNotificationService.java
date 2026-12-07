package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.exception.OrderNotFoundException;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderPickupNotification;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPickupNotificationPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Dedicated service managing customer in-app Click & Collect pickup notifications (SRP — SLE-52 /
 * SLE-280).
 */
@SuppressWarnings("PMD.LawOfDemeter")
public class OrderPickupNotificationService implements ManageOrderNotificationsUseCase {

  public static final String NOTIF_TYPE_ORDER_READY = "ORDER_READY";
  public static final String NOTIF_TYPE_DEADLINE_UPDATED = "DEADLINE_UPDATED";

  private static final DateTimeFormatter SHORT_DEADLINE_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm", Locale.FRENCH)
          .withZone(ZoneId.of("Europe/Paris"));

  private final OrderPickupNotificationPersistencePort notificationPort;
  private final TransactionPort transactionPort;

  public OrderPickupNotificationService(OrderPickupNotificationPersistencePort notificationPort) {
    this(notificationPort, null);
  }

  public OrderPickupNotificationService(
      OrderPickupNotificationPersistencePort notificationPort, TransactionPort transactionPort) {
    this.notificationPort = notificationPort;
    this.transactionPort = transactionPort;
  }

  @Override
  public void recordCustomerNotification(RecordNotificationCommand command) {
    if (command == null || command.customerId() == null || command.customerId().isBlank()) {
      return;
    }
    Runnable saveAction =
        () ->
            notificationPort.save(
                OrderPickupNotification.builder()
                    .uid(UUID.randomUUID())
                    .customerId(command.customerId().trim())
                    .orderReference(command.orderReference())
                    .storeUid(command.storeUid())
                    .storeName(command.storeName())
                    .notificationType(command.notificationType())
                    .title(command.title())
                    .message(command.message())
                    .pickupDeadline(command.pickupDeadline())
                    .createdAt(Instant.now())
                    .build());
    if (transactionPort != null) {
      transactionPort.executeInTransaction(
          () -> {
            saveAction.run();
            return null;
          });
    } else {
      saveAction.run();
    }
  }

  @Override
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

    recordCustomerNotification(
        new RecordNotificationCommand(
            customerId,
            order.getOrderReference(),
            storeUid,
            storeName,
            type,
            title,
            message,
            pickupDeadline));
  }

  @Override
  public List<OrderPickupNotification> findCustomerNotifications(String customerId) {
    if (customerId == null || customerId.isBlank()) {
      return List.of();
    }
    String trimmed = customerId.trim();
    return transactionPort != null
        ? transactionPort.executeReadOnly(
            () -> notificationPort.findTop30ByCustomerIdOrderByCreatedAtDesc(trimmed))
        : notificationPort.findTop30ByCustomerIdOrderByCreatedAtDesc(trimmed);
  }

  @Override
  public OrderPickupNotification markNotificationRead(String customerId, UUID notificationUid) {
    if (customerId == null || customerId.isBlank()) {
      throw new ForbiddenException("Authentification requise.");
    }
    if (transactionPort != null) {
      return transactionPort.executeInTransaction(
          () -> doMarkNotificationRead(customerId, notificationUid));
    }
    return doMarkNotificationRead(customerId, notificationUid);
  }

  private OrderPickupNotification doMarkNotificationRead(String customerId, UUID notificationUid) {
    OrderPickupNotification notif =
        notificationPort
            .findByUid(notificationUid)
            .orElseThrow(() -> new OrderNotFoundException("Notification introuvable."));

    if (!customerId.trim().equals(notif.getCustomerId())) {
      throw new ForbiddenException(
          "Accès refusé : vous ne pouvez modifier que vos propres notifications.");
    }
    if (notif.getReadAt() == null) {
      notif.setReadAt(Instant.now());
      notif = notificationPort.save(notif);
    }
    return notif;
  }

  @Override
  public int markAllNotificationsRead(String customerId) {
    if (customerId == null || customerId.isBlank()) {
      return 0;
    }
    String trimmed = customerId.trim();
    return transactionPort != null
        ? transactionPort.executeInTransaction(
            () -> notificationPort.markAllAsReadByCustomerId(trimmed, Instant.now()))
        : notificationPort.markAllAsReadByCustomerId(trimmed, Instant.now());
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
}
