package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate;
import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate.AnonymizedProductSaleRow;
import fr.miage.collectivit.salesservice.domain.port.in.GetDailyProductSalesUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/**
 * Pure application service computing strictly anonymized daily product sales aggregates per store
 * for downstream Observability Service synchronization (SLE-65).
 */
@RequiredArgsConstructor
public class InternalSalesStatsService implements GetDailyProductSalesUseCase {

  private final OrderItemPersistencePort orderItemPersistencePort;
  private final TransactionPort transactionPort;

  @Override
  public List<DailyProductSalesAggregate> getDailyProductSales(LocalDate from, LocalDate to) {
    return transactionPort.executeReadOnly(() -> computeDailyProductSales(from, to));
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
