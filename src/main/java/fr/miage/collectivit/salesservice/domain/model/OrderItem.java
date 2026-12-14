package fr.miage.collectivit.salesservice.domain.model;

import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderItem {

  private Long id;
  private UUID uid;
  private Order order;
  private UUID storeUid;
  private String storeName;
  private UUID productUid;
  private String productName;
  private BigDecimal unitPrice;
  private Integer quantity;
  private BigDecimal totalPrice;
  @Builder.Default private OrderItemType itemType = OrderItemType.PRODUCT;
  @Builder.Default private Integer pointsCost = 0;
}
