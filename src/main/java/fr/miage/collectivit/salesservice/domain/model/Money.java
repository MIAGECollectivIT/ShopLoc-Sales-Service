package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Immutable Value Object representing a monetary amount in a specific ISO-4217 currency. */
public record Money(BigDecimal amount, String currency) {

  public static final String DEFAULT_CURRENCY = "EUR";

  public Money {
    Objects.requireNonNull(amount, "Money amount must not be null");
    Objects.requireNonNull(currency, "Money currency must not be null");
    amount = amount.setScale(2, RoundingMode.HALF_UP);
  }

  public static Money eur(BigDecimal amount) {
    return new Money(amount, DEFAULT_CURRENCY);
  }

  public static Money zero(String currency) {
    return new Money(BigDecimal.ZERO, currency);
  }

  public Money add(Money other) {
    assertSameCurrency(other);
    return new Money(this.amount.add(other.amount), this.currency);
  }

  public Money subtract(Money other) {
    assertSameCurrency(other);
    return new Money(this.amount.subtract(other.amount), this.currency);
  }

  public boolean isPositive() {
    return this.amount.compareTo(BigDecimal.ZERO) > 0;
  }

  public boolean isGreaterThan(Money other) {
    assertSameCurrency(other);
    return this.amount.compareTo(other.amount) > 0;
  }

  private void assertSameCurrency(Money other) {
    Objects.requireNonNull(other, "Other money must not be null");
    if (!this.currency.equals(other.currency)) {
      throw new IllegalArgumentException(
          "Currency mismatch: " + this.currency + " vs " + other.currency);
    }
  }
}
