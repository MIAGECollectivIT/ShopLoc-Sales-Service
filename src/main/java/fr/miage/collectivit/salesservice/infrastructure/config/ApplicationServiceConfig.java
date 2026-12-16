package fr.miage.collectivit.salesservice.infrastructure.config;

import fr.miage.collectivit.salesservice.application.service.InternalSalesStatsService;
import fr.miage.collectivit.salesservice.application.service.MerchantOrderPickupService;
import fr.miage.collectivit.salesservice.application.service.OfferEvaluationService;
import fr.miage.collectivit.salesservice.application.service.OrderPickupNotificationService;
import fr.miage.collectivit.salesservice.application.service.OrderProcessingService;
import fr.miage.collectivit.salesservice.application.service.PaymentService;
import fr.miage.collectivit.salesservice.application.service.PhysicalSaleService;
import fr.miage.collectivit.salesservice.application.service.SalesSegmentsService;
import fr.miage.collectivit.salesservice.application.service.WalletAuditService;
import fr.miage.collectivit.salesservice.application.service.WalletService;
import fr.miage.collectivit.salesservice.domain.port.in.ManageOrderNotificationsUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ProcessPaymentUseCase;
import fr.miage.collectivit.salesservice.domain.port.in.ResolveSalesSegmentsUseCase;
import fr.miage.collectivit.salesservice.domain.port.out.ApplicationEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.AppliedOfferCodecPort;
import fr.miage.collectivit.salesservice.domain.port.out.BankGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyHoldPort;
import fr.miage.collectivit.salesservice.domain.port.out.LoyaltyRatePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderEventPublisherPort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderItemPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderPickupNotificationPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.OrderStorePickupPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PaymentTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.PhysicalSaleTransactionPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.ReceiptGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.SalesSegmentsPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.StoreGatewayPort;
import fr.miage.collectivit.salesservice.domain.port.out.TransactionPort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletPersistencePort;
import fr.miage.collectivit.salesservice.domain.port.out.WalletTransactionPersistencePort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires pure application services to outbound ports inside the infrastructure layer. */
@Configuration
@SuppressWarnings({"PMD.ExcessiveImports", "PMD.CouplingBetweenObjects"})
public class ApplicationServiceConfig {

  @Bean
  public WalletAuditService walletAuditService(
      WalletPersistencePort walletPort,
      WalletTransactionPersistencePort walletTransactionPort,
      TransactionPort transactionPort) {
    return new WalletAuditService(walletPort, walletTransactionPort, transactionPort);
  }

  @Bean
  public PaymentService paymentService(
      BankGatewayPort bankGatewayPort,
      PaymentTransactionPersistencePort paymentTransactionPort,
      @Autowired(required = false) OrderEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort) {
    return new PaymentService(
        bankGatewayPort, paymentTransactionPort, eventPublisherPort, transactionPort);
  }

  @Bean
  public PhysicalSaleService physicalSaleService(
      PhysicalSaleTransactionPersistencePort physicalSalePort,
      LoyaltyRatePort loyaltyRatePort,
      @Autowired(required = false) OrderEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort,
      StoreGatewayPort storeGatewayPort) {
    return new PhysicalSaleService(
        physicalSalePort, loyaltyRatePort, eventPublisherPort, transactionPort, storeGatewayPort);
  }

  @Bean
  public WalletService walletService(
      WalletPersistencePort walletPort,
      WalletTransactionPersistencePort walletTransactionPort,
      ProcessPaymentUseCase paymentUseCase,
      WalletAuditService walletAuditService,
      TransactionPort transactionPort) {
    return new WalletService(
        walletPort, walletTransactionPort, paymentUseCase, walletAuditService, transactionPort);
  }

  @Bean
  public OrderPickupNotificationService orderPickupNotificationService(
      OrderPickupNotificationPersistencePort notificationPort, TransactionPort transactionPort) {
    return new OrderPickupNotificationService(notificationPort, transactionPort);
  }

  @Bean
  public OfferEvaluationService offerEvaluationService(
      StoreGatewayPort storeGatewayPort, LoyaltyRatePort loyaltyRatePort) {
    return new OfferEvaluationService(storeGatewayPort, loyaltyRatePort);
  }

  @Bean
  public MerchantOrderPickupService merchantOrderPickupService(
      OrderPersistencePort orderPort,
      OrderStorePickupPersistencePort orderStorePickupPort,
      ManageOrderNotificationsUseCase notificationService,
      ApplicationEventPublisherPort eventPublisherPort,
      TransactionPort transactionPort,
      StoreGatewayPort storeGatewayPort) {
    return new MerchantOrderPickupService(
        orderPort,
        orderStorePickupPort,
        notificationService,
        eventPublisherPort,
        transactionPort,
        storeGatewayPort);
  }

  @Bean
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public OrderProcessingService orderProcessingService(
      OrderPersistencePort orderRepository,
      StoreGatewayPort storeClient,
      ApplicationEventPublisherPort applicationEventPublisher,
      PaymentTransactionPersistencePort paymentTransactionRepository,
      WalletTransactionPersistencePort walletTransactionRepository,
      TransactionPort transactionPort,
      @Autowired(required = false) OfferEvaluationService offerEvaluationService,
      @Autowired(required = false) LoyaltyHoldPort loyaltyHoldClient,
      @Autowired(required = false) OrderStorePickupPersistencePort orderStorePickupRepository,
      @Autowired(required = false) AppliedOfferCodecPort appliedOfferCodec,
      @Autowired(required = false) ReceiptGatewayPort receiptGatewayPort) {
    OrderProcessingService service =
        new OrderProcessingService(
            orderRepository,
            storeClient,
            applicationEventPublisher,
            paymentTransactionRepository,
            walletTransactionRepository,
            transactionPort,
            offerEvaluationService,
            loyaltyHoldClient,
            orderStorePickupRepository,
            appliedOfferCodec);
    service.setReceiptGatewayPort(receiptGatewayPort);
    return service;
  }

  @Bean
  public ResolveSalesSegmentsUseCase resolveSalesSegmentsUseCase(
      SalesSegmentsPersistencePort segmentsPersistencePort) {
    return new SalesSegmentsService(segmentsPersistencePort);
  }

  @Bean
  public InternalSalesStatsService internalSalesStatsService(
      OrderItemPersistencePort orderItemPersistencePort,
      OrderPersistencePort orderPersistencePort,
      WalletPersistencePort walletPersistencePort,
      PhysicalSaleTransactionPersistencePort physicalSaleTransactionPersistencePort,
      TransactionPort transactionPort) {
    return new InternalSalesStatsService(
        orderItemPersistencePort,
        orderPersistencePort,
        walletPersistencePort,
        physicalSaleTransactionPersistencePort,
        transactionPort);
  }
}
