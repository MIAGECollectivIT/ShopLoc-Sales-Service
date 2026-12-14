package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.UserSalesActivityAggregate;
import java.time.LocalDate;
import java.util.List;

public interface GetUserSalesActivityUseCase {

  List<UserSalesActivityAggregate> getUserSalesActivity(LocalDate from, LocalDate to);
}

