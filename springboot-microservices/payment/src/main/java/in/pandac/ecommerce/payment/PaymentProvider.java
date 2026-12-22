package in.pandac.ecommerce.payment;

import java.math.BigDecimal;

public interface PaymentProvider {

    String getName();

    PaymentChargeResult charge(PaymentChargeCommand command);

    PaymentRefundResult refund(Payment payment, String reason);

    record PaymentChargeCommand(
            BigDecimal amount,
            PaymentMethod paymentMethod,
            Integer orderId,
            String orderReference,
            String customerId,
            boolean simulateFailure
    ) {}

    record PaymentChargeResult(
            PaymentStatus status,
            String transactionId,
            String failureReason,
            String providerName
    ) {}

    record PaymentRefundResult(
            boolean success,
            String refundTransactionId,
            String failureReason
    ) {}
}
