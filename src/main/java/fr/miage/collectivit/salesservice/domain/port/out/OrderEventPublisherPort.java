package fr.miage.collectivit.salesservice.domain.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OrderEventPublisherPort {

  void publishOrderPaid(OrderPaidMessage message);

  void publishPhysicalPaymentCompleted(PhysicalPaymentMessage message);

  void publishTransactionApproved(TransactionApprovedMessage message);

  record OrderPaidMessage(
      String orderReference,
      String customerId,
      String clientCode,
      BigDecimal totalAmount,
      String currency,
      List<StoreBreakdown> stores,
      Instant timestamp,
      Integer totalPointsCost,
      List<GiftItemBreakdown> gifts) {}

  record StoreBreakdown(UUID storeUid, String storeName, BigDecimal amount) {}

  record GiftItemBreakdown(
      UUID storeUid, UUID giftUid, String giftName, Integer quantity, Integer pointsCost) {}

  record PhysicalPaymentMessage(
      String transactionReference,
      UUID storeUid,
      String clientCode,
      String customerId,
      BigDecimal amount,
      String currency,
      Instant timestamp) {}

  record TransactionApprovedMessage(
      String userId,
      String transactionId,
      String reference,
      Double amount,
      String currency,
      Instant timestamp) {}
}
