package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate.AnonymizedProductSaleRow;
import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OrderItemPersistencePort {

  List<OrderItem> findByStoreUid(UUID storeUid);

  List<AnonymizedProductSaleRow> findAnonymizedProductSalesBetween(
      Instant fromInstant, Instant toExclusive);
}
