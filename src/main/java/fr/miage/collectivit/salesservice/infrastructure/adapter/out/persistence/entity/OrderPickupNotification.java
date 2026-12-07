package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "order_pickup_notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderPickupNotification {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "uid", nullable = false, unique = true)
  private UUID uid;

  @Column(name = "customer_id", nullable = false, length = 64)
  private String customerId;

  @Column(name = "order_reference", nullable = false, length = 64)
  private String orderReference;

  @Column(name = "store_uid", nullable = false)
  private UUID storeUid;

  @Column(name = "store_name", nullable = false, length = 255)
  private String storeName;

  @Column(name = "notification_type", nullable = false, length = 32)
  private String notificationType;

  @Column(name = "title", nullable = false, length = 255)
  private String title;

  @Column(name = "message", nullable = false, length = 1000)
  private String message;

  @Column(name = "pickup_deadline", nullable = false)
  private Instant pickupDeadline;

  @Column(name = "read_at")
  private Instant readAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  protected void onCreate() {
    if (this.uid == null) {
      this.uid = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = Instant.now();
    }
  }
}
