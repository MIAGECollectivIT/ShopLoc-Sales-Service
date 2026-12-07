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
public class PaymentTransaction {

  public static final String RG001_APPROVED_STATUS = "TRANSACTION_APPROVED";
  public static final String RG001_RULE_CODE = "RG001";

  private Long id;
  private UUID uid;
  private String transactionId;
  private String reference;
  private BigDecimal amount;
  private String currency;
  private String status;
  private String authorizationCode;
  private String paymentMethodToken;
  private String userId;
  private Instant createdAt;

  public Money money() {
    String curr = this.currency != null ? this.currency : Money.DEFAULT_CURRENCY;
    return new Money(this.amount != null ? this.amount : BigDecimal.ZERO, curr);
  }

  public boolean isApprovedUnderRg001() {
    return RG001_APPROVED_STATUS.equals(this.status);
  }

  public String getCreatedAtIso() {
    Instant effectiveTime = this.createdAt != null ? this.createdAt : Instant.now();
    return effectiveTime.toString();
  }
}
