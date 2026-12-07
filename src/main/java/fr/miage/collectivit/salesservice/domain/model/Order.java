package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
public class Order {

  private Long id;
  private UUID uid;
  private String orderReference;
  private String customerId;
  private String customerEmail;
  private String clientCode;
  private BigDecimal totalAmount;
  @Builder.Default private BigDecimal discountAmount = BigDecimal.ZERO;
  private String appliedOffersJson;
  @Builder.Default private Integer totalPointsCost = 0;
  private String currency;
  private OrderStatus status;
  private Instant expiresAt;
  private Instant createdAt;
  private Instant updatedAt;
  private Instant receiptSentAt;
  @Builder.Default private List<OrderItem> items = new ArrayList<>();

  public void addItem(OrderItem item) {
    if (this.items == null) {
      this.items = new ArrayList<>();
    }
    this.items.add(item);
    item.setOrder(this);
  }

  public Set<UUID> distinctStoreUids() {
    if (this.items == null || this.items.isEmpty()) {
      return Set.of();
    }
    Set<UUID> uids = new HashSet<>();
    for (OrderItem item : this.items) {
      if (item.getStoreUid() != null) {
        uids.add(item.getStoreUid());
      }
    }
    return uids;
  }
}
