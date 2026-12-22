package in.pandac.ecommerce.order;

import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineMapper;
import in.pandac.ecommerce.orderline.OrderLineResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderMapper {

    private final OrderLineMapper orderLineMapper;

    public Order toOrder(OrderRequest request) {
        ShippingAddress addr = request.shippingAddress();
        return Order.builder()
                .id(request.id())
                .reference(request.reference())
                .idempotencyKey(request.idempotencyKey())
                .totalAmount(request.amount())
                .discountAmount(BigDecimal.ZERO)
                .couponCode(request.couponCode())
                .paymentMethod(request.paymentMethod())
                .customerId(request.customerId())
                .status(OrderStatus.PENDING)
                .shippingStreet(addr != null ? addr.street() : null)
                .shippingHouseNumber(addr != null ? addr.houseNumber() : null)
                .shippingZipCode(addr != null ? addr.zipCode() : null)
                .build();
    }

    public OrderResponse toOrderResponse(Order order, List<OrderLine> lines) {
        ShippingAddress addr = (order.getShippingStreet() != null
                || order.getShippingHouseNumber() != null
                || order.getShippingZipCode() != null)
                ? new ShippingAddress(order.getShippingStreet(), order.getShippingHouseNumber(), order.getShippingZipCode())
                : null;
        List<OrderLineResponse> lineResponses = lines == null
                ? List.of()
                : lines.stream().map(orderLineMapper::toOrderLineResponse).toList();
        String refundStatus = order.getRefundStatus() != null ? order.getRefundStatus() : "NONE";
        return new OrderResponse(
                order.getId(),
                order.getReference(),
                order.getIdempotencyKey(),
                order.getSubtotalAmount(),
                order.getDiscountAmount(),
                order.getCouponCode(),
                order.getTotalAmount(),
                order.getPaymentMethod(),
                order.getStatus(),
                order.getFailureReason(),
                order.getCustomerId(),
                addr,
                order.getPaymentId(),
                order.getCreatedDate(),
                order.getLastModifiedDate(),
                lineResponses,
                order.getRefundId(),
                order.getRefundAmount(),
                refundStatus,
                order.getRefundError(),
                order.getRefundInitiatedAt(),
                order.getRefundedAt(),
                derivePaymentStatus(order.getStatus(), refundStatus)
        );
    }

    /**
     * Derives the authoritative final payment status of an order globally.
     * Any confirmed/fulfilled order remains PAID even if earlier or stale retry attempts failed.
     */
    public static String derivePaymentStatus(OrderStatus status, String refundStatus) {
        String r = refundStatus != null ? refundStatus.trim().toUpperCase() : "NONE";
        if ("REFUNDED".equals(r) || "REFUND_PROCESSING".equals(r) || "REFUND_PENDING".equals(r) || "REFUND_FAILED".equals(r)) {
            return r;
        }
        if (status == null) {
            return "PENDING";
        }
        return switch (status) {
            case CONFIRMED, PROCESSING, SHIPPED, DELIVERED -> "PAID";
            case PAYMENT_FAILED -> "FAILED";
            case CANCELLED -> "UNPAID";
            case PENDING -> "PENDING";
        };
    }
}
