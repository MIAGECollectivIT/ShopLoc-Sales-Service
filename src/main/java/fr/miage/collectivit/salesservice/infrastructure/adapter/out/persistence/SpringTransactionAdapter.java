package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence;

import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SpringTransactionAdapter implements TransactionPort {

  private final TransactionTemplate writeTemplate;
  private final TransactionTemplate readOnlyTemplate;
  private final TransactionTemplate requiresNewTemplate;

  public SpringTransactionAdapter(PlatformTransactionManager transactionManager) {
    this.writeTemplate = new TransactionTemplate(transactionManager);
    this.readOnlyTemplate = new TransactionTemplate(transactionManager);
    this.readOnlyTemplate.setReadOnly(true);
    this.requiresNewTemplate = new TransactionTemplate(transactionManager);
    this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public <T> T executeInTransaction(Supplier<T> action) {
    return writeTemplate.execute(status -> action.get());
  }

  @Override
  public <T> T executeReadOnly(Supplier<T> action) {
    return readOnlyTemplate.execute(status -> action.get());
  }

  @Override
  public void executeInNewTransaction(Runnable action) {
    requiresNewTemplate.executeWithoutResult(status -> action.run());
  }
}
