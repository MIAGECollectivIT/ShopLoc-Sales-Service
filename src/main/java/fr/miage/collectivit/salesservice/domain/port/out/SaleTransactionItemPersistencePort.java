package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.SaleTransactionItem;
import java.util.List;

public interface SaleTransactionItemPersistencePort {

  List<SaleTransactionItem> findBySaleTransactionId(Long saleId);
}
