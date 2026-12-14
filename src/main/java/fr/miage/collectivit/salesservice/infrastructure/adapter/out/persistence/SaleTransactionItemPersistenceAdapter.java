package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.SaleTransactionItem;
import fr.miage.collectivit.salesservice.domain.port.out.SaleTransactionItemPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.SalePersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.SaleTransactionItemRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SaleTransactionItemPersistenceAdapter implements SaleTransactionItemPersistencePort {

  private final SaleTransactionItemRepository repository;
  private final SalePersistenceMapper mapper;

  @Override
  public List<SaleTransactionItem> findBySaleTransactionId(Long saleId) {
    return repository.findBySaleTransactionId(saleId).stream().map(mapper::toDomainItem).toList();
  }
}
