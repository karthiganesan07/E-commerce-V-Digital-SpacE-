package in.pandac.ecommerce.payment;

import org.springframework.stereotype.Service;

@Service
public class PaymentMapper {

    public Payment toPayment(PaymentRequest request) {
        if (request == null) {
            return null;
        }
        return Payment.builder()
                .id(request.id())
                .paymentMethod(request.paymentMethod())
                .amount(request.amount())
                .orderId(request.orderId())
                .orderReference(request.orderReference())
                .customerId(request.customer() != null ? request.customer().id() : null)
                .build();
    }

    public PaymentResponse toPaymentResponse(Payment payment) {
        if (payment == null) {
            return null;
        }
        return new PaymentResponse(
                payment.getId(),
                payment.getTransactionId(),
                payment.getIdempotencyKey(),
                payment.getOrderId(),
                payment.getOrderReference(),
                payment.getCustomerId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                payment.getFailureReason(),
                payment.getProviderName(),
                payment.getCreatedDate(),
                payment.getRefundedAt(),
                payment.getCurrency(),
                payment.getRazorpayOrderId(),
                payment.getRazorpayPaymentId(),
                payment.getRefundId(),
                payment.getRefundAmount(),
                payment.getRefundStatus(),
                payment.getRefundError(),
                payment.getRefundInitiatedAt(),
                payment.getCollectedAt(),
                payment.getCollectedBy(),
                payment.getCollectionReference()
        );
    }
}
