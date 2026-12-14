package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class SaleTransaction {

  public static final String DEFAULT_STATUS = "COMPLETED";

  private Long id;
  private UUID uid;
  private String transactionReference;
  private UUID storeUid;
  private String clientCode;
  private String customerId;
  private BigDecimal amount;
  private String currency;
  private BigDecimal pointsEarned;
  private String pointsRateApplied;
  private String status;
  private Instant createdAt;
  @Builder.Default private List<SaleTransactionItem> items = new ArrayList<>();

  public void addItem(SaleTransactionItem item) {
    if (this.items == null) {
      this.items = new ArrayList<>();
    }
    this.items.add(item);
    item.setSaleTransaction(this);
  }

  public String getCreatedAtIso() {
    Instant effectiveTime = this.createdAt != null ? this.createdAt : Instant.now();
    return effectiveTime.toString();
  }
}
