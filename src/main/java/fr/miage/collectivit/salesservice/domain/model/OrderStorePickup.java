package fr.miage.collectivit.salesservice.domain.model;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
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

  private static final String PICKUP_CODE_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
  private static final int PICKUP_CODE_LENGTH = 6;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private Long id;
  private UUID uid;
  private Order order;
  private UUID storeUid;
  private String storeName;
  private StorePickupStatus status;
  private Instant pickupDeadline;
  private String pickupCode;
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
    if (this.pickupCode == null || this.pickupCode.isBlank()) {
      this.pickupCode = generatePickupCode();
    }
    if (this.validatedAt == null) {
      this.validatedAt = now;
    }
    this.notifiedAt = now;
    this.updatedAt = now;
  }

  public void verifyPickupCode(String candidateCode) {
    if (candidateCode == null || candidateCode.isBlank()) {
      throw new IllegalArgumentException("Le code de retrait est obligatoire.");
    }
    if (this.pickupCode == null || this.pickupCode.isBlank()) {
      throw new IllegalStateException("Aucun code de retrait n'est associé à cette commande.");
    }
    String normalizedCandidate = candidateCode.trim().toUpperCase(Locale.ROOT);
    if (!this.pickupCode.trim().toUpperCase(Locale.ROOT).equals(normalizedCandidate)) {
      throw new IllegalArgumentException("Le code de retrait saisi est invalide.");
    }
  }

  private static String generatePickupCode() {
    StringBuilder builder = new StringBuilder(PICKUP_CODE_LENGTH);
    for (int i = 0; i < PICKUP_CODE_LENGTH; i++) {
      builder.append(PICKUP_CODE_CHARS.charAt(SECURE_RANDOM.nextInt(PICKUP_CODE_CHARS.length())));
    }
    return builder.toString();
  }

  public void markPickedUp(Instant now) {
    this.status = StorePickupStatus.PICKED_UP;
    this.pickedUpAt = now;
    this.updatedAt = now;
  }
}
