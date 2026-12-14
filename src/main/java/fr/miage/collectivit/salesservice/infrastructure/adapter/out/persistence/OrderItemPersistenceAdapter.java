package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.model.OrderItem;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper.OrderPersistenceMapper;
import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.repository.OrderItemRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderItemPersistenceAdapter implements OrderItemPersistencePort {

  private final OrderItemRepository orderItemRepository;
  private final OrderPersistenceMapper mapper;

  @Override
  public List<OrderItem> findByStoreUid(UUID storeUid) {
    return orderItemRepository.findByStoreUid(storeUid).stream().map(mapper::toDomainItem).toList();
  }
}
