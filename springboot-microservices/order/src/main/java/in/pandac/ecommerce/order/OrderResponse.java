package in.pandac.ecommerce.order;

import in.pandac.ecommerce.orderline.OrderLineResponse;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Integer id,
        String reference,
        String idempotencyKey,
        BigDecimal subtotalAmount,
        BigDecimal discountAmount,
        String couponCode,
        BigDecimal totalAmount,
        PaymentMethod paymentMethod,
        OrderStatus status,
        String failureReason,
        String customerId,
        ShippingAddress shippingAddress,
        Integer paymentId,
        LocalDateTime createdDate,
        LocalDateTime lastModifiedDate,
        List<OrderLineResponse> orderLines,
        String refundId,
        BigDecimal refundAmount,
        String refundStatus,
        String refundError,
        LocalDateTime refundInitiatedAt,
        LocalDateTime refundedAt,
        String paymentStatus,
        BigDecimal bulkDiscountAmount,
        LocalDateTime codCollectedAt
) {
    public OrderResponse(
            Integer id,
            String reference,
            String idempotencyKey,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            String couponCode,
            BigDecimal totalAmount,
            PaymentMethod paymentMethod,
            OrderStatus status,
            String failureReason,
            String customerId,
            ShippingAddress shippingAddress,
            Integer paymentId,
            LocalDateTime createdDate,
            LocalDateTime lastModifiedDate,
            List<OrderLineResponse> orderLines
    ) {
        this(id, reference, idempotencyKey, subtotalAmount, discountAmount, couponCode, totalAmount,
                paymentMethod, status, failureReason, customerId, shippingAddress, paymentId,
                createdDate, lastModifiedDate, orderLines,
                null, null, "NONE", null, null, null,
                OrderMapper.derivePaymentStatus(status, "NONE"), BigDecimal.ZERO, null);
    }

    public OrderResponse(
            Integer id,
            String reference,
            String idempotencyKey,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            String couponCode,
            BigDecimal totalAmount,
            PaymentMethod paymentMethod,
            OrderStatus status,
            String failureReason,
            String customerId,
            ShippingAddress shippingAddress,
            Integer paymentId,
            LocalDateTime createdDate,
            LocalDateTime lastModifiedDate,
            List<OrderLineResponse> orderLines,
            String refundId,
            BigDecimal refundAmount,
            String refundStatus,
            String refundError,
            LocalDateTime refundInitiatedAt,
            LocalDateTime refundedAt
    ) {
        this(id, reference, idempotencyKey, subtotalAmount, discountAmount, couponCode, totalAmount,
                paymentMethod, status, failureReason, customerId, shippingAddress, paymentId,
                createdDate, lastModifiedDate, orderLines,
                refundId, refundAmount, refundStatus, refundError, refundInitiatedAt, refundedAt,
                OrderMapper.derivePaymentStatus(status, refundStatus), BigDecimal.ZERO, null);
    }

    public OrderResponse(
            Integer id,
            String reference,
            String idempotencyKey,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            String couponCode,
            BigDecimal totalAmount,
            PaymentMethod paymentMethod,
            OrderStatus status,
            String failureReason,
            String customerId,
            ShippingAddress shippingAddress,
            Integer paymentId,
            LocalDateTime createdDate,
            LocalDateTime lastModifiedDate,
            List<OrderLineResponse> orderLines,
            String refundId,
            BigDecimal refundAmount,
            String refundStatus,
            String refundError,
            LocalDateTime refundInitiatedAt,
            LocalDateTime refundedAt,
            String paymentStatus
    ) {
        this(id, reference, idempotencyKey, subtotalAmount, discountAmount, couponCode, totalAmount,
                paymentMethod, status, failureReason, customerId, shippingAddress, paymentId,
                createdDate, lastModifiedDate, orderLines,
                refundId, refundAmount, refundStatus, refundError, refundInitiatedAt, refundedAt,
                paymentStatus, BigDecimal.ZERO, null);
    }
}
