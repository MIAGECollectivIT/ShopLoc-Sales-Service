package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SuppressWarnings("PMD.TooManyFields")
public class WalletTransaction {

  private Long id;
  private UUID uid;
  private Wallet wallet;
  private String userId;
  private String transactionReference;
  private BigDecimal amount;
  private WalletTransactionType type;
  private String status;
  private String paymentReference;
  private String idempotencyKey;
  private UUID storeUid;
  private String storeName;
  private String orderReference;
  private String description;
  private BigDecimal balanceAfter;
  private Instant createdAt;
}
