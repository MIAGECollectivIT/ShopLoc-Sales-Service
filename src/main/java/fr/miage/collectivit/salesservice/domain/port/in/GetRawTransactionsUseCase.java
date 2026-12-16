package fr.miage.collectivit.salesservice.domain.port.in;

import fr.miage.collectivit.salesservice.domain.model.RawTransactionLine;
import java.time.LocalDate;
import java.util.List;

/** Input port returning raw per-store transaction lines over a date range (SLE-66). */
public interface GetRawTransactionsUseCase {

  List<RawTransactionLine> getRawTransactions(LocalDate from, LocalDate to);
}
