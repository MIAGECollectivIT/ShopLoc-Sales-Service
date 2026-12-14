package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate;
import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate.AnonymizedProductSaleRow;
import fr.miage.collectivit.salesservice.domain.model.UserSalesActivityAggregate;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.port.in.GetDailyProductSalesUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.GetUserSalesActivityUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/**
 * Pure application service computing strictly anonymized daily product sales and user activity
 * aggregates for downstream Observability Service synchronization & CSV export (SLE-65 / SLE-66).
 */
@RequiredArgsConstructor
public class InternalSalesStatsService
    implements GetDailyProductSalesUseCase, GetUserSalesActivityUseCase {

  private final OrderItemPersistencePort orderItemPersistencePort;
  private final OrderPersistencePort orderPersistencePort;
  private final WalletPersistencePort walletPersistencePort;
  private final TransactionPort transactionPort;

  @Override
  public List<DailyProductSalesAggregate> getDailyProductSales(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeDailyProductSales(from, to));
  }

  @Override
  public List<UserSalesActivityAggregate> getUserSalesActivity(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeUserSalesActivity(from, to));
  }

  private List<UserSalesActivityAggregate> computeUserSalesActivity(LocalDate from, LocalDate to) {
    Instant fromInstant = from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant toExclusive = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

    Map<String, Instant> lastPurchases =
        orderPersistencePort.findLastPurchaseByCustomerBetween(fromInstant, toExclusive);
    Map<String, BigDecimal> walletBalances = new LinkedHashMap<>();
    for (Wallet w : walletPersistencePort.findAll()) {
      if (w.getUserId() != null && w.getBalance() != null) {
        walletBalances.put(w.getUserId(), w.getBalance().setScale(2, RoundingMode.HALF_UP));
      }
    }

    List<UserSalesActivityAggregate> results = new ArrayList<>(lastPurchases.size());
    for (Map.Entry<String, Instant> entry : lastPurchases.entrySet()) {
      String userId = entry.getKey();
      LocalDate lastDate = entry.getValue().atOffset(ZoneOffset.UTC).toLocalDate();
      BigDecimal balance =
          walletBalances.getOrDefault(userId, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
      results.add(new UserSalesActivityAggregate(sha256(userId), balance, lastDate));
    }
    return results;
  }

  private List<DailyProductSalesAggregate> computeDailyProductSales(LocalDate from, LocalDate to) {
    Instant fromInstant = from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant toExclusive = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

    List<AnonymizedProductSaleRow> rows =
        orderItemPersistencePort.findAnonymizedProductSalesBetween(fromInstant, toExclusive);

    Map<AggregationKey, MutableAccumulator> grouped = new LinkedHashMap<>();
    for (AnonymizedProductSaleRow row : rows) {
      LocalDate metricDate = row.createdAt().atOffset(ZoneOffset.UTC).toLocalDate();
      AggregationKey key = createKey(row.storeUid(), metricDate, row.productName());
      MutableAccumulator acc =
          grouped.computeIfAbsent(key, ignored -> createAccumulator(row.productUid()));
      acc.add(row.quantity(), row.totalPrice());
    }

    return grouped.entrySet().stream()
        .map(
            entry -> {
              AggregationKey k = entry.getKey();
              MutableAccumulator v = entry.getValue();
              return new DailyProductSalesAggregate(
                  k.storeUid(),
                  k.metricDate(),
                  v.productUid,
                  k.productName(),
                  v.quantitySold,
                  v.revenueEur.setScale(2, RoundingMode.HALF_UP));
            })
        .sorted(
            Comparator.comparing(DailyProductSalesAggregate::metricDate)
                .thenComparing(DailyProductSalesAggregate::storeUid)
                .thenComparing(DailyProductSalesAggregate::productName))
        .toList();
  }

  private AggregationKey createKey(UUID storeUid, LocalDate metricDate, String productName) {
    return new AggregationKey(storeUid, metricDate, productName);
  }

  private MutableAccumulator createAccumulator(UUID productUid) {
    return new MutableAccumulator(productUid);
  }

  private static String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }

  private record AggregationKey(UUID storeUid, LocalDate metricDate, String productName) {}

  private static final class MutableAccumulator {
    private final UUID productUid;
    private long quantitySold;
    private BigDecimal revenueEur = BigDecimal.ZERO;

    private MutableAccumulator(UUID productUid) {
      this.productUid = productUid;
    }

    private void add(long qty, BigDecimal revenue) {
      this.quantitySold += qty;
      this.revenueEur = this.revenueEur.add(revenue);
    }
  }
}
