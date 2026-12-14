package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderPaidKafkaEvent(
    @NotBlank String orderReference,
    String customerId,
    String clientCode,
    @NotNull @DecimalMin("0.00") BigDecimal totalAmount,
    String currency,
    List<StoreOrderBreakdown> stores,
    @NotNull Instant timestamp,
    Integer totalPointsCost,
    List<OrderGiftItemBreakdown> gifts) {

  public OrderPaidKafkaEvent(
      String orderReference,
      String customerId,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      List<StoreOrderBreakdown> stores,
      Instant timestamp) {
    this(
        orderReference,
        customerId,
        clientCode,
        totalAmount,
        currency,
        stores,
        timestamp,
        0,
        List.of());
  }
}
