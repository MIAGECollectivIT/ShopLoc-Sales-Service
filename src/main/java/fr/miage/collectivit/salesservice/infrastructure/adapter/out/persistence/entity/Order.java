package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity;

import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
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

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SuppressWarnings("PMD.TooManyFields")
public class Order {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "uid", nullable = false, unique = true)
  private UUID uid;

  @Column(name = "order_reference", nullable = false, unique = true, length = 64)
  private String orderReference;

  @Column(name = "customer_id", length = 64)
  private String customerId;

  @Column(name = "customer_email", length = 255)
  private String customerEmail;

  @Column(name = "client_code", length = 32)
  private String clientCode;

  @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
  private BigDecimal totalAmount;

  @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
  @Builder.Default
  private BigDecimal discountAmount = BigDecimal.ZERO;

  @Column(name = "applied_offers_json", columnDefinition = "TEXT")
  private String appliedOffersJson;

  @Column(name = "total_points_cost", nullable = false)
  @Builder.Default
  private Integer totalPointsCost = 0;

  @Column(name = "currency", nullable = false, length = 3)
  private String currency;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private OrderStatus status;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "receipt_sent_at")
  private Instant receiptSentAt;

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
  @Builder.Default
  private List<OrderItem> items = new ArrayList<>();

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

  @PrePersist
  protected void onCreate() {
    Instant now = Instant.now();
    if (this.uid == null) {
      this.uid = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    if (this.updatedAt == null) {
      this.updatedAt = now;
    }
    if (this.currency == null) {
      this.currency = "EUR";
    }
    if (this.status == null) {
      this.status = OrderStatus.PENDING_PAYMENT;
    }
    if (this.discountAmount == null) {
      this.discountAmount = BigDecimal.ZERO;
    }
    if (this.totalPointsCost == null) {
      this.totalPointsCost = 0;
    }
  }

  @PreUpdate
  protected void onUpdate() {
    this.updatedAt = Instant.now();
  }
}
