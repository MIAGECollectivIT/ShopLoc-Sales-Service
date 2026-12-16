package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate;
import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate.AnonymizedProductSaleRow;
import fr.miage.collectivit.salesservice.domain.model.Order;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import fr.miage.collectivit.salesservice.domain.model.RawTransactionLine;
import fr.miage.collectivit.salesservice.domain.model.SaleTransactionItem;
import fr.miage.collectivit.salesservice.domain.model.UserSalesActivityAggregate;
import fr.miage.collectivit.salesservice.domain.model.Wallet;
import fr.miage.collectivit.salesservice.domain.port.in.GetDailyProductSalesUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.GetRawTransactionsUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.GetUserSalesActivityUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PhysicalSaleTransactionPersistencePort;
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
@SuppressWarnings({
  "PMD.ExcessiveImports",
  "PMD.CouplingBetweenObjects",
  "PMD.LawOfDemeter",
  "PMD.AvoidInstantiatingObjectsInLoops",
  "PMD.CyclomaticComplexity",
  "PMD.NPathComplexity"
})
public class InternalSalesStatsService
    implements GetDailyProductSalesUseCase, GetUserSalesActivityUseCase, GetRawTransactionsUseCase {

  private static final String CHANNEL_CLICK_AND_COLLECT = "CLICK_AND_COLLECT";
  private static final String CHANNEL_PHYSICAL = "PHYSICAL";
  private static final String DEFAULT_CURRENCY = "EUR";
  private static final String PAYMENT_ONLINE = "ONLINE";

  private final OrderItemPersistencePort orderItemPersistencePort;
  private final OrderPersistencePort orderPersistencePort;
  private final WalletPersistencePort walletPersistencePort;
  private final PhysicalSaleTransactionPersistencePort physicalSaleTransactionPersistencePort;
  private final TransactionPort transactionPort;

  @Override
  public List<DailyProductSalesAggregate> getDailyProductSales(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeDailyProductSales(from, to));
  }

  @Override
  public List<UserSalesActivityAggregate> getUserSalesActivity(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeUserSalesActivity(from, to));
  }

  @Override
  public List<RawTransactionLine> getRawTransactions(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeRawTransactions(from, to));
  }

  private List<RawTransactionLine> computeRawTransactions(LocalDate from, LocalDate to) {
    Instant fromInstant = from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant toExclusive = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

    List<RawTransactionLine> lines = new ArrayList<>();
    for (Order order : orderPersistencePort.findOrdersCreatedBetween(fromInstant, toExclusive)) {
      appendOrderTransactionLines(order, lines);
    }
    for (PhysicalSaleTransaction tx :
        physicalSaleTransactionPersistencePort.findByCreatedAtBetween(fromInstant, toExclusive)) {
      lines.add(toPhysicalLine(tx));
    }
    lines.sort(
        Comparator.comparing(
                RawTransactionLine::timestampUtc, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(
                RawTransactionLine::transactionReference,
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(
                RawTransactionLine::storeUid, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(
                RawTransactionLine::storeName, Comparator.nullsLast(Comparator.naturalOrder())));
    return lines;
  }

  private void appendOrderTransactionLines(Order order, List<RawTransactionLine> target) {
    List<OrderItem> items = order.getItems();
    if (items == null || items.isEmpty()) {
      return;
    }
    Map<String, StoreOrderAccumulator> perStore = new LinkedHashMap<>();
    for (OrderItem item : items) {
      UUID storeUid = item.getStoreUid();
      String storeName = item.getStoreName();
      if (storeUid == null && (storeName == null || storeName.isBlank())) {
        continue;
      }
      String key = storeUid != null ? storeUid.toString() : "NAME:" + storeName;
      perStore
          .computeIfAbsent(key, ignored -> new StoreOrderAccumulator(storeUid, storeName))
          .add(item);
    }
    String userHash = hashCustomer(order.getCustomerId());
    String currency = order.getCurrency() != null ? order.getCurrency() : DEFAULT_CURRENCY;
    String status = order.getStatus() != null ? order.getStatus().name() : "";
    for (StoreOrderAccumulator acc : perStore.values()) {
      target.add(
          new RawTransactionLine(
              order.getOrderReference(),
              order.getCreatedAt(),
              CHANNEL_CLICK_AND_COLLECT,
              acc.storeUid,
              acc.storeName,
              acc.amountEur.setScale(2, RoundingMode.HALF_UP),
              currency,
              acc.itemsCount,
              acc.pointsCost,
              BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
              PAYMENT_ONLINE,
              status,
              userHash));
    }
  }

  private RawTransactionLine toPhysicalLine(PhysicalSaleTransaction tx) {
    int itemsCount = 0;
    if (tx.getItems() != null) {
      for (SaleTransactionItem item : tx.getItems()) {
        itemsCount += item.getQuantity() != null ? item.getQuantity() : 0;
      }
    }
    if (itemsCount == 0) {
      itemsCount = 1;
    }
    BigDecimal amount =
        tx.getAmount() != null
            ? tx.getAmount().setScale(2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    BigDecimal earned =
        tx.getPointsEarned() != null
            ? tx.getPointsEarned().setScale(1, RoundingMode.HALF_UP)
            : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
    return new RawTransactionLine(
        tx.getTransactionReference(),
        tx.getCreatedAt(),
        CHANNEL_PHYSICAL,
        tx.getStoreUid(),
        null,
        amount,
        tx.getCurrency() != null ? tx.getCurrency() : DEFAULT_CURRENCY,
        itemsCount,
        0,
        earned,
        tx.getPaymentMethod() != null ? tx.getPaymentMethod() : "",
        tx.getStatus() != null ? tx.getStatus() : "",
        hashCustomer(tx.getCustomerId()));
  }

  private static String hashCustomer(String customerId) {
    if (customerId == null || customerId.isBlank()) {
      return "";
    }
    return sha256(customerId);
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

  private static final class StoreOrderAccumulator {
    private final UUID storeUid;
    private final String storeName;
    private BigDecimal amountEur = BigDecimal.ZERO;
    private int itemsCount;
    private int pointsCost;

    private StoreOrderAccumulator(UUID storeUid, String storeName) {
      this.storeUid = storeUid;
      this.storeName = storeName;
    }

    private void add(OrderItem item) {
      if (item.getTotalPrice() != null) {
        this.amountEur = this.amountEur.add(item.getTotalPrice());
      }
      if (item.getQuantity() != null) {
        this.itemsCount += item.getQuantity();
      }
      if (item.getPointsCost() != null) {
        this.pointsCost += item.getPointsCost();
      }
    }
  }
}
