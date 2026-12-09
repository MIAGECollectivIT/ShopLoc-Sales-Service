package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity;

import fr.miage.collectivit.salesservice.domain.model.StorePickupStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "order_store_pickups")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderStorePickup {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "uid", nullable = false, unique = true)
  private UUID uid;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false)
  private Order order;

  @Column(name = "store_uid", nullable = false)
  private UUID storeUid;

  @Column(name = "store_name", length = 255)
  private String storeName;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private StorePickupStatus status;

  @Column(name = "pickup_deadline")
  private Instant pickupDeadline;

  @Column(name = "pickup_code", length = 16)
  private String pickupCode;

  @Column(name = "validated_at")
  private Instant validatedAt;

  @Column(name = "picked_up_at")
  private Instant pickedUpAt;

  @Column(name = "notified_at")
  private Instant notifiedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @PrePersist
  protected void onCreate() {
    Instant now = Instant.now();
    if (this.uid == null) {
      this.uid = UUID.randomUUID();
    }
    if (this.status == null) {
      this.status = StorePickupStatus.PENDING_PREPARATION;
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    if (this.updatedAt == null) {
      this.updatedAt = now;
    }
  }

  @PreUpdate
  protected void onUpdate() {
    this.updatedAt = Instant.now();
  }

  public boolean isReadyForPickup() {
    return this.status == StorePickupStatus.READY_FOR_PICKUP;
  }

  public boolean isPickedUp() {
    return this.status == StorePickupStatus.PICKED_UP;
  }

  public boolean isPendingPreparation() {
    return this.status == StorePickupStatus.PENDING_PREPARATION;
  }

  public void markReady(String resolvedStoreName, Instant deadline, Instant now) {
    this.storeName = resolvedStoreName;
    this.status = StorePickupStatus.READY_FOR_PICKUP;
    this.pickupDeadline = deadline;
    if (this.validatedAt == null) {
      this.validatedAt = now;
    }
    this.notifiedAt = now;
    this.updatedAt = now;
  }

  public void markPickedUp(Instant now) {
    this.status = StorePickupStatus.PICKED_UP;
    this.pickedUpAt = now;
    this.updatedAt = now;
  }
}
