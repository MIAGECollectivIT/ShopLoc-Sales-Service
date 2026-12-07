package fr.miage.collectivit.salesservice.domain.port.out;

import fr.miage.collectivit.salesservice.domain.model.AppliedOffer;
import java.util.List;

/** Outbound port for serializing/deserializing applied promotional offers. */
public interface AppliedOfferCodecPort {

  String serialize(List<AppliedOffer> offers);

  List<AppliedOffer> deserialize(String json);
}
