package fr.miage.collectivit.salesservice.domain.port.out;

import java.util.function.Supplier;

/** Outbound port abstracting transaction boundaries for the application layer. */
public interface TransactionPort {

  <T> T executeInTransaction(Supplier<T> action);

  <T> T executeReadOnly(Supplier<T> action);

  void executeInNewTransaction(Runnable action);
}
