package fr.miage.collectivit.salesservice.domain.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PhysicalSaleTransaction extends SaleTransaction {

  private String merchantId;
  private String paymentMethod;
}
