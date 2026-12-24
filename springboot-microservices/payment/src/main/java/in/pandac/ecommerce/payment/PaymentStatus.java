package in.pandac.ecommerce.payment;

public enum PaymentStatus {
    PENDING,
    PAYMENT_DUE_ON_DELIVERY,
    SUCCEEDED,
    FAILED,
    REFUND_PENDING,
    REFUND_PROCESSING,
    REFUNDED,
    REFUND_FAILED
}
