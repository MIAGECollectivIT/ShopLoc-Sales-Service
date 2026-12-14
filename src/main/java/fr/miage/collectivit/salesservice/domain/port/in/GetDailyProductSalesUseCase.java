package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.DailyProductSalesAggregate;
import java.time.LocalDate;
import java.util.List;

public interface GetDailyProductSalesUseCase {

  List<DailyProductSalesAggregate> getDailyProductSales(LocalDate from, LocalDate to);
}
