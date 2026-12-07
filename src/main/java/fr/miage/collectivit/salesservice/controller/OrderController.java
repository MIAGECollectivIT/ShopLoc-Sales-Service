package fr.miage.collectivit.salesservice.controller;

import fr.miage.collectivit.salesservice.dto.CreateOrderRequest;
import fr.miage.collectivit.salesservice.dto.OfferEvaluationResult;
import fr.miage.collectivit.salesservice.dto.OrderResponse;
import fr.miage.collectivit.salesservice.dto.PageResponse;
import fr.miage.collectivit.salesservice.dto.UpdateOrderStatusRequest;
import fr.miage.collectivit.salesservice.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.model.OrderStatus;
import fr.miage.collectivit.salesservice.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.security.RequiresRole;
import fr.miage.collectivit.salesservice.security.UserRole;
import fr.miage.collectivit.salesservice.service.OrderProcessingService;
import fr.miage.collectivit.salesservice.service.receipt.ReceiptEmailService;
import fr.miage.collectivit.salesservice.service.receipt.ReceiptPdfService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/v1/sales/orders")
@Tag(
    name = "Orders",
    description = "Multi-store click & collect order lifecycle and lock management (SLE-186)")
@RequiredArgsConstructor
@SuppressWarnings({
  "PMD.ExcessiveImports",
  "PMD.AvoidDuplicateLiterals",
  "PMD.CouplingBetweenObjects",
  "PMD.TooManyMethods"
})
public class OrderController {

  private static final String CODE_401 = "401";
  private static final String MSG_UNAUTHORIZED = "Unauthorized - Bearer token required";

  private final OrderProcessingService orderProcessingService;
  private final ReceiptPdfService receiptPdfService;
  private final ReceiptEmailService receiptEmailService;
  private final fr.miage.collectivit.salesservice.client.StoreClient storeClient;

  @PostMapping
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Create multi-store click & collect order",
      description =
          "Validates cart line items, calculates amounts per merchant store, locks the order under PENDING_PAYMENT status and initializes the expiration window.")
  @ApiResponses(
      value = {
        @ApiResponse(
            responseCode = "201",
            description = "Order created and locked under PENDING_PAYMENT"),
        @ApiResponse(responseCode = "400", description = "Invalid order payload or empty items"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED)
      })
  public ResponseEntity<OrderResponse> createOrder(
      @Valid @RequestBody CreateOrderRequest requestDto, HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String userEmail = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_EMAIL);
    String clientCode = (String) request.getAttribute(JwtAuthInterceptor.ATTR_CLIENT_CODE);
    String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);

    OrderResponse response =
        (rawToken != null && !rawToken.isBlank())
            ? orderProcessingService.createOrder(
                requestDto,
                new OrderProcessingService.CustomerContext(userId, userEmail, clientCode, rawToken))
            : orderProcessingService.createOrder(requestDto, userId, userEmail, clientCode);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @PostMapping("/preview")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Preview Click & Collect cart promotional offers",
      description =
          "Evaluates eligible merchant offers (discounts and free products) for the current cart without creating an order or reserving stock.")
  public ResponseEntity<OfferEvaluationResult> previewOrder(
      @Valid @RequestBody CreateOrderRequest requestDto, HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
    OfferEvaluationResult preview =
        (rawToken != null && !rawToken.isBlank())
            ? orderProcessingService.previewOrder(requestDto, userId, rawToken)
            : orderProcessingService.previewOrder(requestDto, userId);
    return ResponseEntity.ok(preview);
  }

  @GetMapping("/customers/{userId}/stores/{storeUid}/has-purchase")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(summary = "Check whether a customer has at least one settled purchase in a store")
  public ResponseEntity<Map<String, Boolean>> hasCustomerPurchasedInStore(
      @PathVariable String userId, @PathVariable UUID storeUid, HttpServletRequest request) {
    verifySelfOrPrivileged(userId, request);
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
      Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(rawToken);
      if (!merchantStoreUids.contains(storeUid)) {
        throw new ForbiddenException(
            "Access denied: merchants can only check purchases for their own stores");
      }
    }
    boolean hasPurchase = orderProcessingService.hasCustomerPurchasedInStore(userId, storeUid);
    return ResponseEntity.ok(Map.of("hasPurchase", hasPurchase));
  }

  @GetMapping("/customers/{userId}/purchased-stores")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(summary = "List store UIDs where a customer has at least one settled purchase")
  public ResponseEntity<List<UUID>> getCustomerPurchasedStores(
      @PathVariable String userId, HttpServletRequest request) {
    verifySelfOrPrivileged(userId, request);
    List<UUID> purchasedStores = orderProcessingService.getCustomerPurchasedStoreUids(userId);
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
      Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(rawToken);
      purchasedStores = purchasedStores.stream().filter(merchantStoreUids::contains).toList();
    }
    return ResponseEntity.ok(purchasedStores);
  }

  private void verifySelfOrPrivileged(String targetUserId, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    if (UserRole.CLIENT.name().equalsIgnoreCase(role)) {
      String callerUserId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
      if (callerUserId == null || !callerUserId.equals(targetUserId)) {
        throw new ForbiddenException("Access denied: clients can only query their own purchases");
      }
    }
  }

  @GetMapping
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "List orders for authenticated caller",
      description =
          "Returns the order history for the caller (or all orders if caller is an administrator).")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Orders retrieved successfully"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED)
      })
  public ResponseEntity<List<OrderResponse>> getOrders(HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);

    return ResponseEntity.ok(orderProcessingService.getOrders(userId, role));
  }

  @GetMapping("/page")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "List paginated orders for authenticated caller",
      description = "Returns paginated order history.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Orders retrieved successfully"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED)
      })
  public ResponseEntity<PageResponse<OrderResponse>> getOrdersPage(
      Pageable pageable, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);

    return ResponseEntity.ok(orderProcessingService.getOrders(userId, role, pageable));
  }

  @GetMapping("/{reference}")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Retrieve order by reference",
      description = "Returns order details, items and merchant breakdowns for the given reference.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Order found"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description =
                "Forbidden - Caller cannot access an order belonging to another customer"),
        @ApiResponse(responseCode = "404", description = "Order not found")
      })
  public ResponseEntity<OrderResponse> getOrderByReference(
      @PathVariable String reference, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);

    OrderResponse order = orderProcessingService.getOrderByReference(reference);
    verifyOrderReadAccess(order, role, userId, rawToken);
    return ResponseEntity.ok(order);
  }

  @PostMapping("/{reference}/itinerary")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Calculate optimized Click & Collect pickup tour for order",
      description =
          "Extracts store pickup locations from the order and calls Store Service to compute the optimal route and Google Maps link.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Itinerary calculated successfully"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(responseCode = "404", description = "Order not found")
      })
  public ResponseEntity<fr.miage.collectivit.salesservice.dto.itinerary.OptimizeItineraryResponse>
      getOrderItinerary(
          @PathVariable String reference,
          @RequestBody(required = false)
              fr.miage.collectivit.salesservice.dto.itinerary.OrderItineraryRequest request,
          HttpServletRequest httpRequest) {
    String role = (String) httpRequest.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) httpRequest.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String rawToken = (String) httpRequest.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);

    OrderResponse order = orderProcessingService.getOrderByReference(reference);
    verifyOrderReadAccess(order, role, userId, rawToken);

    if (order.storeSummaries() == null || order.storeSummaries().isEmpty()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Aucun commerce associé à cette commande.");
    }

    List<UUID> storeUids =
        order.storeSummaries().stream()
            .map(fr.miage.collectivit.salesservice.dto.OrderStoreSummaryResponse::storeUid)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

    if (storeUids.isEmpty()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Aucun identifiant de commerce valide (storeUid) n'est associé à cette commande.");
    }

    var optRequest = buildOptimizeRequest(storeUids, request);
    var response = storeClient.optimizeItinerary(optRequest);
    return ResponseEntity.ok(response);
  }

  private fr.miage.collectivit.salesservice.dto.itinerary.OptimizeItineraryRequest
      buildOptimizeRequest(
          List<UUID> storeUids,
          fr.miage.collectivit.salesservice.dto.itinerary.OrderItineraryRequest request) {
    if (request == null) {
      return new fr.miage.collectivit.salesservice.dto.itinerary.OptimizeItineraryRequest(
          storeUids,
          null,
          null,
          null,
          fr.miage.collectivit.salesservice.dto.itinerary.TransportMode.DRIVING,
          null);
    }
    var transportMode =
        request.transportMode() != null
            ? request.transportMode()
            : fr.miage.collectivit.salesservice.dto.itinerary.TransportMode.DRIVING;
    return new fr.miage.collectivit.salesservice.dto.itinerary.OptimizeItineraryRequest(
        storeUids,
        request.originLatitude(),
        request.originLongitude(),
        request.originAddress(),
        transportMode,
        request.departureTime());
  }

  @PatchMapping("/{reference}/status")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Update order status",
      description =
          "Transitions the order status (e.g. to PAID once payment is authorized, or CANCELLED). Clients may update their own orders; merchants and administrators may update any.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Order status updated"),
        @ApiResponse(responseCode = "400", description = "Invalid status value"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Role or ownership check failed"),
        @ApiResponse(responseCode = "404", description = "Order not found")
      })
  public ResponseEntity<OrderResponse> updateOrderStatus(
      @PathVariable String reference,
      @Valid @RequestBody UpdateOrderStatusRequest requestDto,
      HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
    OrderResponse existingOrder = orderProcessingService.getOrderByReference(reference);
    verifyOrderReadAccess(existingOrder, role, userId, rawToken);
    enforceStatusTransitionRules(
        existingOrder, reference, requestDto.status(), role, userId, rawToken);

    return ResponseEntity.ok(
        orderProcessingService.updateOrderStatus(reference, requestDto.status()));
  }

  private void enforceStatusTransitionRules(
      OrderResponse existingOrder,
      String reference,
      String targetStatus,
      String role,
      String userId,
      String rawToken) {
    if (UserRole.ADMIN.name().equalsIgnoreCase(role)) {
      return;
    }

    boolean isPaidTransition = OrderStatus.PAID.name().equalsIgnoreCase(targetStatus);
    boolean isCancelTransition = OrderStatus.CANCELLED.name().equalsIgnoreCase(targetStatus);

    if (UserRole.CLIENT.name().equalsIgnoreCase(role)) {
      enforceClientStatusRules(existingOrder, isPaidTransition, isCancelTransition);
    } else if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      enforceMerchantStatusRules(
          existingOrder, targetStatus, userId, rawToken, isPaidTransition, isCancelTransition);
    }

    if (isPaidTransition
        && (UserRole.CLIENT.name().equalsIgnoreCase(role)
            || UserRole.MERCHANT.name().equalsIgnoreCase(role))) {
      orderProcessingService.verifyOrderPaymentSettled(reference);
    }
  }

  private void enforceClientStatusRules(
      OrderResponse existingOrder, boolean isPaidTransition, boolean isCancelTransition) {
    if (!isPaidTransition && !isCancelTransition) {
      throw new ForbiddenException(
          "Access denied: clients are only permitted to pay or cancel their own pending orders");
    }
    if (existingOrder == null
        || !OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(existingOrder.status())) {
      throw new ForbiddenException(
          "Access denied: clients can only cancel orders in PENDING_PAYMENT status");
    }
  }

  private void enforceMerchantStatusRules(
      OrderResponse existingOrder,
      String targetStatus,
      String userId,
      String rawToken,
      boolean isPaidTransition,
      boolean isCancelTransition) {
    boolean isOwner =
        existingOrder != null && userId != null && userId.equals(existingOrder.customerId());
    if (isOwner) {
      boolean isPendingOrder =
          OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(existingOrder.status());
      boolean isAllowedCustomerTransition =
          isPendingOrder && (isPaidTransition || isCancelTransition);
      if (!isAllowedCustomerTransition) {
        orderProcessingService.verifyMerchantOwnsOrderStore(existingOrder, rawToken);
      }
    }
    boolean isCompletedTransition = OrderStatus.COMPLETED.name().equalsIgnoreCase(targetStatus);
    if (isCompletedTransition
        && existingOrder != null
        && !OrderStatus.PAID.name().equalsIgnoreCase(existingOrder.status())) {
      throw new ForbiddenException(
          "Access denied: only PAID orders can be transitioned to COMPLETED");
    }
  }

  @GetMapping("/{identifier}/receipt")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Download official purchase proof and click & collect receipt as PDF (SLE-21)",
      description =
          "Generates and streams the official PDF receipt for a paid order. Clients can only download receipts for their own orders.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "PDF receipt generated and streamed"),
        @ApiResponse(responseCode = "401", description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access another user's receipt"),
        @ApiResponse(responseCode = "404", description = "Order not found"),
        @ApiResponse(responseCode = "409", description = "Conflict - Order has not been paid yet")
      })
  public ResponseEntity<byte[]> downloadOrderReceipt(
      @PathVariable String identifier, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    OrderResponse order = orderProcessingService.getOrderByReference(identifier);

    verifyReceiptDownloadAccess(order, role, userId);

    byte[] pdfBytes = receiptPdfService.generateReceiptPdf(order);
    boolean isCompleted = OrderStatus.COMPLETED.name().equalsIgnoreCase(order.status());
    String prefix = isCompleted ? "facture-" : "bon-de-retrait-";
    String filename = prefix + order.orderReference() + ".pdf";

    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .body(pdfBytes);
  }

  @PostMapping("/{identifier}/resend-receipt")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Resend official receipt email with PDF attachment (SLE-21)",
      description =
          "Dispatches the official proof of purchase email with attached PDF to the customer.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Receipt email retransmitted"),
        @ApiResponse(responseCode = "401", description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access this order"),
        @ApiResponse(responseCode = "404", description = "Order not found"),
        @ApiResponse(responseCode = "409", description = "Conflict - Order has not been paid yet")
      })
  public ResponseEntity<Map<String, Object>> resendOrderReceipt(
      @PathVariable String identifier, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    OrderResponse order = orderProcessingService.getOrderByReference(identifier);

    verifyReceiptDownloadAccess(order, role, userId);

    boolean sent = receiptEmailService.resendReceiptEmail(identifier);
    return ResponseEntity.ok(Map.of("success", sent, "orderReference", order.orderReference()));
  }

  private void verifyReceiptDownloadAccess(OrderResponse order, String role, String userId) {
    boolean isAllowedStatus =
        OrderStatus.PAID.name().equalsIgnoreCase(order.status())
            || OrderStatus.COMPLETED.name().equalsIgnoreCase(order.status());
    if (!isAllowedStatus) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Impossible de générer le bon de retrait : la commande n'a pas encore été réglée (statut actuel : "
              + order.status()
              + ")");
    }

    if (UserRole.ADMIN.name().equalsIgnoreCase(role)) {
      return;
    }

    boolean isOwner = order != null && userId != null && userId.equals(order.customerId());
    if (isOwner) {
      return;
    }

    throw new ForbiddenException(
        "Accès refusé : vous ne pouvez télécharger la preuve d'achat que pour vos propres commandes");
  }

  private void verifyOrderReadAccess(
      OrderResponse order, String role, String userId, String rawToken) {
    if (UserRole.ADMIN.name().equalsIgnoreCase(role)) {
      return;
    }

    boolean isOwner = order != null && userId != null && userId.equals(order.customerId());
    if (isOwner) {
      return;
    }

    if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      orderProcessingService.verifyMerchantOwnsOrderStore(order, rawToken);
      return;
    }

    if (UserRole.CLIENT.name().equalsIgnoreCase(role)) {
      throw new ForbiddenException("Access denied: you can only consult your own orders");
    }

    throw new ForbiddenException("Access denied: you do not have permission to view this order");
  }
}
