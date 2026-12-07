package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Inbound port (Use Case) for in-store physical sales transactions. */
public interface ProcessPhysicalSaleUseCase {

  PhysicalSaleTransaction recordPhysicalSale(
      RecordPhysicalSaleCommand command, String callerUserId);

  PhysicalSaleTransaction getPhysicalSaleByReference(String reference);

  Optional<PhysicalSaleTransaction> findPhysicalSaleByReference(String reference);

  void verifyMerchantOwnsStore(UUID storeUid, String callerRole, String rawBearerToken);

  record RecordPhysicalSaleCommand(
      UUID storeUid,
      String clientCode,
      String customerId,
      BigDecimal amount,
      String currency,
      String paymentMethod) {}
}
