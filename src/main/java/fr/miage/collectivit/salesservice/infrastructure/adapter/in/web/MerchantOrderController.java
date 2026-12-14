package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.port.in.ManageMerchantPickupUseCase;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.ConfirmStoreOrderPickupRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.MerchantStoreOrderResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.ValidateStoreOrderPickupRequest;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/sales/stores/{storeUid}/orders")
@Tag(
    name = "Merchant Click & Collect Pickup",
    description = "Merchant order preparation, pickup deadline assignment and pickup confirmation")
@RequiredArgsConstructor
public class MerchantOrderController {

  private final ManageMerchantPickupUseCase merchantOrderPickupService;

  @GetMapping
  @RequiresRole({UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "List Click & Collect orders received by a merchant store",
      description =
          "Returns paid and completed orders restricted strictly to the items belonging to the specified store.")
  public ResponseEntity<List<MerchantStoreOrderResponse>> getStoreOrders(
      @PathVariable UUID storeUid,
      @RequestParam(value = "status", required = false) String status,
      HttpServletRequest request) {
    verifyMerchantOwnsStore(storeUid, request);
    return ResponseEntity.ok(
        merchantOrderPickupService.getStoreOrders(storeUid, status).stream()
            .map(MerchantStoreOrderResponse::fromDomain)
            .toList());
  }

  @GetMapping("/lookup")
  @RequiresRole({UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Lookup a ready Click & Collect order by pickup code or QR code",
      description =
          "Finds the READY_FOR_PICKUP order for the specified store matching the customer's 6-character pickup code.")
  public ResponseEntity<MerchantStoreOrderResponse> lookupStoreOrderByPickupCode(
      @PathVariable UUID storeUid,
      @RequestParam("pickupCode") String pickupCode,
      HttpServletRequest request) {
    verifyMerchantOwnsStore(storeUid, request);
    return ResponseEntity.ok(
        MerchantStoreOrderResponse.fromDomain(
            merchantOrderPickupService.lookupStoreOrderByPickupCode(storeUid, pickupCode)));
  }

  @PatchMapping("/{reference}/ready")
  @RequiresRole({UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Validate order readiness and fix mandatory pickup deadline",
      description =
          "Marks the store portion of a Click & Collect order as READY_FOR_PICKUP, sets or updates the pickup deadline, and triggers email + in-app customer notifications.")
  public ResponseEntity<MerchantStoreOrderResponse> validateStoreOrderReady(
      @PathVariable UUID storeUid,
      @PathVariable String reference,
      @Valid @RequestBody ValidateStoreOrderPickupRequest requestDto,
      HttpServletRequest request) {
    verifyMerchantOwnsStore(storeUid, request);
    return ResponseEntity.ok(
        MerchantStoreOrderResponse.fromDomain(
            merchantOrderPickupService.validateStoreOrderReady(
                storeUid, reference, requestDto.pickupDeadline())));
  }

  @PatchMapping("/{reference}/pickup")
  @RequiresRole({UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Confirm customer in-store pickup for this merchant store",
      description =
          "Marks the store portion as PICKED_UP and automatically transitions the global order to COMPLETED once all stores are picked up.")
  public ResponseEntity<MerchantStoreOrderResponse> markStoreOrderPickedUp(
      @PathVariable UUID storeUid,
      @PathVariable String reference,
      @Valid @RequestBody ConfirmStoreOrderPickupRequest requestDto,
      HttpServletRequest request) {
    verifyMerchantOwnsStore(storeUid, request);
    return ResponseEntity.ok(
        MerchantStoreOrderResponse.fromDomain(
            merchantOrderPickupService.markStoreOrderPickedUp(
                storeUid, reference, requestDto.pickupCode())));
  }

  private void verifyMerchantOwnsStore(UUID storeUid, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
    merchantOrderPickupService.verifyMerchantOwnsStore(storeUid, role, rawToken);
  }
}
