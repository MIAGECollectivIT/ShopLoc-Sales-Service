package fr.miage.collectivit.salesservice.domain.model;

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
public class OrderStorePickup {

  private Long id;
  private UUID uid;
  private Order order;
  private UUID storeUid;
  private String storeName;
  private StorePickupStatus status;
  private Instant pickupDeadline;
  private Instant validatedAt;
  private Instant pickedUpAt;
  private Instant notifiedAt;
  private Instant createdAt;
  private Instant updatedAt;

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
