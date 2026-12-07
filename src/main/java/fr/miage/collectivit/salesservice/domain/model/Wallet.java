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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Wallet {

  private Long id;
  private UUID uid;
  private String userId;
  private BigDecimal balance;
  private String currency;
  private Instant createdAt;
  private Instant updatedAt;
  @Builder.Default private List<WalletTransaction> transactions = new ArrayList<>();
}
