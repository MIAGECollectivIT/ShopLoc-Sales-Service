package fr.miage.collectivit.salesservice.domain.model;

import fr.miage.collectivit.salesservice.domain.exception.InsufficientWalletBalanceException;
import java.math.BigDecimal;
import java.math.RoundingMode;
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

  /** Credits the wallet with a strictly positive amount and returns the new balance. */
  public BigDecimal credit(BigDecimal amount) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Le montant du crédit doit être supérieur à zéro.");
    }
    BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
    BigDecimal current =
        this.balance != null ? this.balance : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    this.balance = current.add(normalized).setScale(2, RoundingMode.HALF_UP);
    this.updatedAt = Instant.now();
    return this.balance;
  }

  /** Debits the wallet if sufficient balance is available and returns the new balance. */
  public BigDecimal debit(BigDecimal amount) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Le montant du débit doit être supérieur à zéro.");
    }
    BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
    BigDecimal current =
        this.balance != null ? this.balance : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    if (current.compareTo(normalized) < 0) {
      throw new InsufficientWalletBalanceException(
          "Solde insuffisant sur votre porte-monnaie (solde disponible : " + current + " €)");
    }
    this.balance = current.subtract(normalized).setScale(2, RoundingMode.HALF_UP);
    this.updatedAt = Instant.now();
    return this.balance;
  }
}
