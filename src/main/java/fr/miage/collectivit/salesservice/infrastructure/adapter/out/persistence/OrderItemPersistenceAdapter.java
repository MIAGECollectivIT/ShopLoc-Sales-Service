package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate.AnonymizedProductSaleRow;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.model.OrderItemType;
import fr.miage.collectivit.salesservice.domain.model.OrderStatus;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.OrderPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderItemRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderItemPersistenceAdapter implements OrderItemPersistencePort {

  private static final List<OrderStatus> PAID_STATUSES =
      List.of(OrderStatus.PAID, OrderStatus.COMPLETED);

  private final OrderItemRepository orderItemRepository;
  private final OrderPersistenceMapper mapper;

  @Override
  public List<OrderItem> findByStoreUid(UUID storeUid) {
    return orderItemRepository.findByStoreUid(storeUid).stream().map(mapper::toDomainItem).toList();
  }

  @Override
  public List<AnonymizedProductSaleRow> findAnonymizedProductSalesBetween(
      Instant fromInstant, Instant toExclusive) {
    List<Object[]> rows =
        orderItemRepository.findAnonymizedProductSalesBetween(
            OrderItemType.PRODUCT, PAID_STATUSES, fromInstant, toExclusive);
    List<AnonymizedProductSaleRow> result = new ArrayList<>(rows.size());
    for (Object[] row : rows) {
      if (row == null || row.length < 6 || row[0] == null || row[2] == null || row[3] == null) {
        continue;
      }
      result.add(
          new AnonymizedProductSaleRow(
              (UUID) row[0],
              (UUID) row[1],
              ((String) row[2]).trim(),
              (Instant) row[3],
              row[4] != null ? ((Number) row[4]).longValue() : 0L,
              row[5] != null ? (BigDecimal) row[5] : BigDecimal.ZERO));
    }
    return result;
  }
}
