package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.Order;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Inbound port (Use Case) for Click & Collect order lifecycle management. */
public interface ManageOrdersUseCase {

  boolean hasCustomerPurchasedInStore(String userId, UUID storeUid);

  List<UUID> getCustomerPurchasedStoreUids(String userId);

  Optional<Order> resolveDomainOrder(String identifier);

  void verifyOrderPaymentSettled(String orderReference);

  void markReceiptSent(String orderReference);

  void expirePendingOrders();
}
