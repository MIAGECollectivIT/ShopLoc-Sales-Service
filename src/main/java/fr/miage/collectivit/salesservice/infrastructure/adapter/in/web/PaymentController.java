package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.PaymentTransaction;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase.AuthorizePaymentCommand;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PageResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PaymentAuthorizationRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PaymentAuthorizationResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.UserPaymentTransactionResponse;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/v1/sales/payments", "/api/v1/payments"})
@Tag(
    name = "Payments",
    description = "Bank payment authorization and transaction audit endpoints (RG001)")
@RequiredArgsConstructor
@SuppressWarnings("PMD.ExcessiveImports")
public class PaymentController {

  private static final String CODE_200 = "200";
  private static final String CODE_401 = "401";
  private static final String MSG_UNAUTHORIZED = "Unauthorized - Bearer token required";

  private final ProcessPaymentUseCase paymentService;

  @PostMapping("/authorize")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Authorize a payment transaction",
      description =
          "Forwards the payment request to the external bank gateway emulator, enforces RG001 approval, and persists the transaction audit record.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = CODE_200, description = "Payment authorized under RG001"),
        @ApiResponse(responseCode = "400", description = "Invalid payment request payload"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(responseCode = "502", description = "External bank gateway unavailable")
      })
  public ResponseEntity<PaymentAuthorizationResponse> authorizePayment(
      @Valid @RequestBody PaymentAuthorizationRequest requestDto, HttpServletRequest request) {
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    PaymentTransaction authorized =
        paymentService.authorizePayment(
            new AuthorizePaymentCommand(
                requestDto.amount(),
                requestDto.currency(),
                requestDto.reference(),
                requestDto.paymentToken()),
            userId);
    return ResponseEntity.ok(PaymentAuthorizationResponse.fromDomain(authorized));
  }

  @GetMapping("/{reference}")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Retrieve a payment transaction by reference",
      description = "Returns the most recent payment authorization record matching the reference.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = CODE_200, description = "Payment transaction found"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access another user's payment transaction"),
        @ApiResponse(responseCode = "404", description = "Payment transaction not found")
      })
  public ResponseEntity<PaymentAuthorizationResponse> getPaymentByReference(
      @PathVariable String reference, HttpServletRequest request) {
    String role = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String userId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    PaymentAuthorizationResponse response =
        PaymentAuthorizationResponse.fromDomain(paymentService.findPaymentByReference(reference));
    verifyPaymentAccess(reference, role, userId);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/users/{userId}/transactions")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Extract approved payment transactions for a user within a time interval",
      description =
          "Retrieves all approved payment transactions (TRANSACTION_APPROVED) for the given user between 'from' and 'to' timestamps.")
  @ApiResponses(
      value = {
        @ApiResponse(responseCode = CODE_200, description = "Transactions retrieved successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid date range parameters"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access another user's transactions")
      })
  public ResponseEntity<List<UserPaymentTransactionResponse>> getUserTransactions(
      @PathVariable UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      HttpServletRequest request) {
    String targetUserId = verifyUserTransactionsAccess(userId, request);
    return ResponseEntity.ok(
        paymentService.findUserApprovedPayments(targetUserId, from, to).stream()
            .map(UserPaymentTransactionResponse::fromDomain)
            .toList());
  }

  @GetMapping("/users/{userId}/transactions/page")
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Extract paginated approved payment transactions for a user within a time interval",
      description =
          "Retrieves paginated approved payment transactions for the given user between 'from' and 'to' timestamps.")
  @ApiResponses(
      value = {
        @ApiResponse(
            responseCode = CODE_200,
            description = "Paginated transactions retrieved successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid date range parameters"),
        @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
        @ApiResponse(
            responseCode = "403",
            description = "Forbidden - Caller cannot access another user's transactions")
      })
  public ResponseEntity<PageResponse<UserPaymentTransactionResponse>> getUserTransactionsPage(
      @PathVariable UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      Pageable pageable,
      HttpServletRequest request) {
    String targetUserId = verifyUserTransactionsAccess(userId, request);
    DomainPage<PaymentTransaction> page =
        paymentService.findUserApprovedPayments(
            targetUserId,
            from,
            to,
            new DomainPageRequest(pageable.getPageNumber(), pageable.getPageSize()));
    List<UserPaymentTransactionResponse> content =
        page.content().stream().map(UserPaymentTransactionResponse::fromDomain).toList();
    return ResponseEntity.ok(
        PageResponse.from(
            new DomainPage<>(
                content,
                page.pageNumber(),
                page.pageSize(),
                page.totalElements(),
                page.totalPages())));
  }

  private String verifyUserTransactionsAccess(UUID userId, HttpServletRequest request) {
    String authenticatedRole = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);
    String authenticatedUserId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String targetUserId = userId.toString();

    if (!UserRole.ADMIN.name().equalsIgnoreCase(authenticatedRole)
        && (authenticatedUserId == null || !authenticatedUserId.equalsIgnoreCase(targetUserId))) {
      throw new ForbiddenException(
          "Access denied: you do not have permission to view transactions of another user");
    }
    return targetUserId;
  }

  private void verifyPaymentAccess(String reference, String role, String userId) {
    if (UserRole.ADMIN.name().equalsIgnoreCase(role)) {
      return;
    }
    String ownerUserId = paymentService.getUserIdByReference(reference);
    if (ownerUserId == null || !ownerUserId.equalsIgnoreCase(userId)) {
      throw new ForbiddenException(
          "Access denied: you do not have permission to view this payment transaction");
    }
  }
}
