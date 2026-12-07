package fr.miage.collectivit.salesservice.infrastructure.adapter.out.codec;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.miage.collectivit.salesservice.domain.model.AppliedOffer;
import fr.miage.collectivit.salesservice.domain.port.out.AppliedOfferCodecPort;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JacksonAppliedOfferCodecAdapter implements AppliedOfferCodecPort {

  private static final ObjectMapper OFFER_MAPPER = new ObjectMapper();

  @Override
  public String serialize(List<AppliedOffer> offers) {
    if (offers == null || offers.isEmpty()) {
      return null;
    }
    try {
      return OFFER_MAPPER.writeValueAsString(offers);
    } catch (JsonProcessingException ex) {
      if (log.isWarnEnabled()) {
        log.warn("Could not serialize applied offers: {}", ex.getMessage());
      }
      return null;
    }
  }

  @Override
  public List<AppliedOffer> deserialize(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return OFFER_MAPPER.readValue(json, new TypeReference<List<AppliedOffer>>() {});
    } catch (JsonProcessingException ex) {
      if (log.isWarnEnabled()) {
        log.warn("Could not deserialize applied offers: {}", ex.getMessage());
      }
      return List.of();
    }
  }
}
