package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderPickupNotificationResponse;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/sales/orders/notifications")
@Tag(
    name = "Order Pickup Notifications",
    description = "Customer in-app Click & Collect pickup readiness notifications (SLE-52)")
@RequiredArgsConstructor
public class OrderNotificationController {

  private final ManageOrderNotificationsUseCase notificationService;

  @GetMapping
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(summary = "List recent in-app Click & Collect pickup notifications for caller")
  public ResponseEntity<List<OrderPickupNotificationResponse>> getCustomerNotifications(
      HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    return ResponseEntity.ok(
        notificationService.findCustomerNotifications(userId).stream()
            .map(OrderPickupNotificationResponse::fromDomain)
            .toList());
  }

  @PatchMapping("/{notificationUid}/read")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(summary = "Mark a single pickup notification as read")
  public ResponseEntity<OrderPickupNotificationResponse> markNotificationRead(
      @PathVariable UUID notificationUid, HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    return ResponseEntity.ok(
        OrderPickupNotificationResponse.fromDomain(
            notificationService.markNotificationRead(userId, notificationUid)));
  }

  @PostMapping("/read-all")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(summary = "Mark all unread pickup notifications as read for caller")
  public ResponseEntity<Map<String, Integer>> markAllNotificationsRead(HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    int updated = notificationService.markAllNotificationsRead(userId);
    return ResponseEntity.ok(Map.of("updatedCount", updated));
  }
}
