package fr.miage.collectivit.salesservice.application.service;

import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.StoreDailyProductAggregateDto;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderItemRepository;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes strictly anonymized daily product sales aggregates per store for downstream
 * Observability Service synchronization (SLE-65).
 */
@Service
@RequiredArgsConstructor
public class InternalSalesStatsService {

  private static final List<OrderStatus> PAID_STATUSES =
      List.of(OrderStatus.PAID, OrderStatus.COMPLETED);

  private final OrderItemRepository orderItemRepository;

  @Transactional(readOnly = true)
  public List<StoreDailyProductAggregateDto> getDailyProductSales(LocalDate from, LocalDate to) {
    Instant fromInstant = from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant toExclusive = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

    List<Object[]> rows =
        orderItemRepository.findAnonymizedProductSalesBetween(
            OrderItemType.PRODUCT, PAID_STATUSES, fromInstant, toExclusive);

    Map<AggregationKey, MutableAccumulator> grouped = new LinkedHashMap<>();
    for (Object[] row : rows) {
      if (row == null || row.length < 6 || row[0] == null || row[2] == null || row[3] == null) {
        continue;
      }
      UUID storeUid = (UUID) row[0];
      UUID productUid = (UUID) row[1];
      String productName = ((String) row[2]).trim();
      LocalDate metricDate = ((Instant) row[3]).atOffset(ZoneOffset.UTC).toLocalDate();
      long qty = row[4] != null ? ((Number) row[4]).longValue() : 0L;
      BigDecimal revenue = row[5] != null ? (BigDecimal) row[5] : BigDecimal.ZERO;

      AggregationKey key = createKey(storeUid, metricDate, productName);
      MutableAccumulator acc =
          grouped.computeIfAbsent(key, ignored -> createAccumulator(productUid));
      acc.add(qty, revenue);
    }

    return grouped.entrySet().stream()
        .map(
            entry -> {
              AggregationKey k = entry.getKey();
              MutableAccumulator v = entry.getValue();
              return new StoreDailyProductAggregateDto(
                  k.storeUid(),
                  k.metricDate(),
                  v.productUid,
                  k.productName(),
                  v.quantitySold,
                  v.revenueEur.setScale(2, RoundingMode.HALF_UP));
            })
        .sorted(
            Comparator.comparing(StoreDailyProductAggregateDto::metricDate)
                .thenComparing(StoreDailyProductAggregateDto::storeUid)
                .thenComparing(StoreDailyProductAggregateDto::productName))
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
