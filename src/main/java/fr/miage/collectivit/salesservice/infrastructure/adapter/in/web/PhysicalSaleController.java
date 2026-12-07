package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPhysicalSaleUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPhysicalSaleUseCase.RecordPhysicalSaleCommand;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PhysicalSaleRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PhysicalSaleResponse;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/sales/physical")
@Tag(
    name = "Physical Sales",
    description = "In-store cashier physical checkout and loyalty points attribution")
@RequiredArgsConstructor
public class PhysicalSaleController {

  private final ProcessPhysicalSaleUseCase physicalSaleService;
  private final StoreGatewayPort storeClient;

  @PostMapping
  @RequiresRole({UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Register in-store physical sale checkout",
      description =
          "Records an in-store physical checkout transaction for an identified customer and attributes loyalty points according to the merchant store rate.")
  @ApiResponses(
      value = {
        @ApiResponse(
            responseCode = "201",
            description = "Physical sale recorded and loyalty points attributed"),
        @ApiResponse(responseCode = "400", description = "Invalid sale request payload"),
        @ApiResponse(responseCode = "401", description = "Unauthorized - Bearer token required"),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Role MERCHANT or ADMIN required")
      })
  public ResponseEntity<PhysicalSaleResponse> recordPhysicalSale(
      @Valid @RequestBody PhysicalSaleRequest requestDto, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      String rawToken = (String) request.getAttribute(JwtAuthInterceptor.ATTR_RAW_TOKEN);
      Set<UUID> merchantStoreUids = storeClient.getMerchantStoreUids(rawToken);
      if (requestDto.storeUid() == null || !merchantStoreUids.contains(requestDto.storeUid())) {
        throw new ForbiddenException(
            "Access denied: merchants can only record sales for their own stores");
      }
    }
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    PhysicalSaleResponse response =
        PhysicalSaleResponse.fromDomain(
            physicalSaleService.recordPhysicalSale(
                new RecordPhysicalSaleCommand(
                    requestDto.storeUid(),
                    requestDto.clientCode(),
                    requestDto.customerId(),
                    requestDto.amount(),
                    requestDto.currency(),
                    requestDto.paymentMethod()),
                userId));
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @GetMapping("/{reference}")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Retrieve physical sale transaction by reference",
      description = "Returns the physical sale transaction audit record matching the reference.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = "200", description = "Physical sale transaction found"),
        @ApiResponse(responseCode = "401", description = "Unauthorized - Bearer token required"),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access another customer's physical sale"),
        @ApiResponse(responseCode = "404", description = "Physical sale transaction not found")
      })
  public ResponseEntity<PhysicalSaleResponse> getPhysicalSaleByReference(
      @PathVariable String reference, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    PhysicalSaleResponse response =
        PhysicalSaleResponse.fromDomain(physicalSaleService.getPhysicalSaleByReference(reference));
    verifyPhysicalSaleAccess(response, role, userId);
    return ResponseEntity.ok(response);
  }

  private void verifyPhysicalSaleAccess(PhysicalSaleResponse response, String role, String userId) {
    if (UserRole.ADMIN.name().equalsIgnoreCase(role)) {
      return;
    }
    if (UserRole.MERCHANT.name().equalsIgnoreCase(role)) {
      if (response.merchantId() != null && response.merchantId().equalsIgnoreCase(userId)) {
        return;
      }
      throw new fr.miage.collectivit.salesservice.domain.exception.ForbiddenException(
          "Access denied: merchants can only view their own store sales");
    }
    if (response.customerId() != null && response.customerId().equalsIgnoreCase(userId)) {
      return;
    }
    throw new fr.miage.collectivit.salesservice.domain.exception.ForbiddenException(
        "Access denied: you do not have permission to view this physical sale");
  }
}
