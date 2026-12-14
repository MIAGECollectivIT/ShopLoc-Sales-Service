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
public class OrderPickupNotification {

  private Long id;
  private UUID uid;
  private String customerId;
  private String orderReference;
  private UUID storeUid;
  private String storeName;
  private String notificationType;
  private String title;
  private String message;
  private Instant pickupDeadline;
  private Instant readAt;
  private Instant createdAt;
}
