package fr.miage.collectivit.salesservice.infrastructure.adapter.in.event;

import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.OrderItemResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Domain event published when a merchant validates Click & Collect readiness and sets or updates
 * the pickup deadline for their store (SLE-52 / SLE-280).
 */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record OrderReadyForPickupEvent(
    String orderReference,
    String customerId,
    String customerEmail,
    String clientCode,
    UUID storeUid,
    String storeName,
    Instant pickupDeadline,
    BigDecimal storeSubtotal,
    List<OrderItemResponse> items,
    boolean deadlineUpdated) {}
