package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web;

import fr.miage.collectivit.salesservice.domain.exception.ForbiddenException;
import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import fr.miage.collectivit.salesservice.domain.model.WalletTransaction;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.DebitWalletCommand;
import fr.miage.collectivit.salesservice.domain.port.in.ManageWalletUseCase.ReloadWalletCommand;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.PageResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletDebitRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletReloadRequest;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletResponse;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.WalletTransactionResponse;
import fr.miage.collectivit.salesservice.infrastructure.security.JwtAuthInterceptor;
import fr.miage.collectivit.salesservice.infrastructure.security.RequiresRole;
import fr.miage.collectivit.salesservice.infrastructure.security.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/sales/wallet")
@Tag(
    name = "Wallet",
    description =
        "Digital citizen wallet, real-time balance, online bank reloads, and transaction history (SLE-15, SLE-17, SLE-18)")
@RequiredArgsConstructor
@SuppressWarnings({"PMD.AvoidDuplicateLiterals", "PMD.ExcessiveImports"})
public class WalletController {

  private static final String CODE_401 = "401";
  private static final String MSG_UNAUTHORIZED = "Unauthorized - Bearer token required";

  private final ManageWalletUseCase walletService;

  @GetMapping({"", "/users/{userId}"})
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Consult digital wallet balance in real time (SLE-17)",
      description =
          "Retrieves the current euro balance and details of the authenticated citizen's wallet.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet retrieved successfully"),
    @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
    @ApiResponse(responseCode = "403", description = "Forbidden")
  })
  public ResponseEntity<WalletResponse> getWallet(
      @PathVariable(value = "userId", required = false) UUID requestedUserId,
      HttpServletRequest request) {
    String authenticatedUserId = resolveUserId(requestedUserId, request);
    return ResponseEntity.ok(
        WalletResponse.fromSnapshot(walletService.getWallet(authenticatedUserId)));
  }

  @PostMapping({"/reload", "/users/{userId}/reload"})
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Reload wallet online by credit card (SLE-15)",
      description =
          "Recharges the digital wallet with a custom amount between 5 € and 100 € through the bank payment gateway.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet reloaded successfully"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid reload amount (outside 5€ - 100€ range or weekly limit exceeded)"),
    @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
    @ApiResponse(responseCode = "403", description = "Forbidden"),
    @ApiResponse(responseCode = "502", description = "Bank payment gateway rejected authorization")
  })
  public ResponseEntity<WalletResponse> reloadWallet(
      @Valid @RequestBody WalletReloadRequest reloadRequest,
      @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyHeader,
      @PathVariable(value = "userId", required = false) UUID requestedUserId,
      HttpServletRequest request) {
    String authenticatedUserId = resolveUserId(requestedUserId, request);
    String idempotencyKey =
        (idempotencyHeader != null && !idempotencyHeader.isBlank())
            ? idempotencyHeader.trim()
            : reloadRequest.idempotencyKey();
    return ResponseEntity.ok(
        WalletResponse.fromSnapshot(
            walletService.reload(
                authenticatedUserId,
                new ReloadWalletCommand(
                    reloadRequest.amount(), reloadRequest.paymentToken(), idempotencyKey))));
  }

  @GetMapping({"/transactions", "/users/{userId}/transactions"})
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Consult transaction history in real time (SLE-18)",
      description =
          "Returns the ordered list of credit and debit transactions with amounts and partner store names.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Transaction history retrieved successfully"),
    @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
    @ApiResponse(responseCode = "403", description = "Forbidden")
  })
  public ResponseEntity<List<WalletTransactionResponse>> getTransactions(
      @PathVariable(value = "userId", required = false) UUID requestedUserId,
      HttpServletRequest request) {
    String authenticatedUserId = resolveUserId(requestedUserId, request);
    return ResponseEntity.ok(
        walletService.findTransactionsByUser(authenticatedUserId).stream()
            .map(WalletTransactionResponse::fromDomain)
            .toList());
  }

  @GetMapping({"/transactions/page", "/users/{userId}/transactions/page"})
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Consult paginated transaction history in real time (SLE-18)",
      description =
          "Returns a paginated slice of credit and debit transactions with amounts and partner store names.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Paginated transaction history retrieved successfully"),
    @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
    @ApiResponse(responseCode = "403", description = "Forbidden")
  })
  public ResponseEntity<PageResponse<WalletTransactionResponse>> getTransactionsPage(
      @PathVariable(value = "userId", required = false) UUID requestedUserId,
      Pageable pageable,
      HttpServletRequest request) {
    String authenticatedUserId = resolveUserId(requestedUserId, request);
    DomainPage<WalletTransaction> page =
        walletService.findTransactionsByUser(
            authenticatedUserId,
            new DomainPageRequest(pageable.getPageNumber(), pageable.getPageSize()));
    List<WalletTransactionResponse> content =
        page.content().stream().map(WalletTransactionResponse::fromDomain).toList();
    return ResponseEntity.ok(
        PageResponse.from(
            new DomainPage<>(
                content,
                page.pageNumber(),
                page.pageSize(),
                page.totalElements(),
                page.totalPages())));
  }

  @PostMapping({"/debit", "/users/{userId}/debit"})
  @RequiresRole({UserRole.CLIENT, UserRole.MERCHANT, UserRole.ADMIN})
  @Operation(
      summary = "Debit wallet for a purchase (SLE-18)",
      description =
          "Deducts an amount from the wallet for a store purchase and records the transaction.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet debited successfully"),
    @ApiResponse(responseCode = "400", description = "Insufficient funds or invalid amount"),
    @ApiResponse(responseCode = CODE_401, description = MSG_UNAUTHORIZED),
    @ApiResponse(responseCode = "403", description = "Forbidden")
  })
  public ResponseEntity<WalletResponse> debitWallet(
      @Valid @RequestBody WalletDebitRequest debitRequest,
      @PathVariable(value = "userId", required = false) UUID requestedUserId,
      HttpServletRequest request) {
    String authenticatedUserId = resolveUserId(requestedUserId, request);
    return ResponseEntity.ok(
        WalletResponse.fromSnapshot(
            walletService.debit(
                authenticatedUserId,
                new DebitWalletCommand(
                    debitRequest.amount(),
                    debitRequest.storeUid(),
                    debitRequest.storeName(),
                    debitRequest.orderReference(),
                    debitRequest.description()))));
  }

  private String resolveUserId(UUID requestedUserId, HttpServletRequest request) {
    String authUserId = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ID);
    String authRole = (String) request.getAttribute(JwtAuthInterceptor.ATTR_USER_ROLE);

    // Only administrators are permitted to query or operate on behalf of another user ID
    if (UserRole.ADMIN.name().equalsIgnoreCase(authRole) && requestedUserId != null) {
      return requestedUserId.toString();
    }
    // All other users are strictly bound to their authenticated token subject
    if (authUserId != null && !authUserId.isBlank()) {
      return authUserId.trim();
    }
    throw new ForbiddenException("Missing authenticated user context");
  }
}
