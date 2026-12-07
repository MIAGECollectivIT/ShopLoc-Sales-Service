package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.PhysicalSaleTransaction;
import java.util.Optional;

/** Inbound port (Use Case) for in-store physical sales transactions. */
public interface ProcessPhysicalSaleUseCase {

  Optional<PhysicalSaleTransaction> findPhysicalSaleByReference(String reference);
}
