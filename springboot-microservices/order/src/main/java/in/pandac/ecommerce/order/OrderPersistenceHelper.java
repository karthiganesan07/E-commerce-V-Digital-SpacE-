package in.pandac.ecommerce.order;

import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.product.PurchaseResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderPersistenceHelper {

    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SavedOrderWithLines savePendingOrder(
            Order order,
            List<PurchaseResponse> purchasedProducts
    ) {
        return savePendingOrder(order, purchasedProducts, java.util.Map.of());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SavedOrderWithLines savePendingOrder(
            Order order,
            List<PurchaseResponse> purchasedProducts,
            java.util.Map<Integer, in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteLineResponse> bulkByProductId
    ) {
        Order savedOrder = orderRepository.save(order);
        List<OrderLine> lines = purchasedProducts.stream()
                .map(item -> {
                    var bulkLine = bulkByProductId != null ? bulkByProductId.get(item.productId()) : null;
                    BigDecimal baseUnitPrice = item.price() != null ? item.price() : BigDecimal.ZERO;
                    BigDecimal effectiveUnitPrice = bulkLine != null && bulkLine.bulkUnitPrice() != null
                            ? bulkLine.bulkUnitPrice()
                            : baseUnitPrice;
                    BigDecimal lineTotal = effectiveUnitPrice
                            .multiply(BigDecimal.valueOf(item.quantity()))
                            .setScale(2, RoundingMode.HALF_UP);
                    BigDecimal lineBulkSavings = bulkLine != null && bulkLine.lineBulkSavings() != null
                            ? bulkLine.lineBulkSavings()
                            : BigDecimal.ZERO;
                    String ruleName = bulkLine != null ? bulkLine.appliedRuleName() : null;
                    return OrderLine.builder()
                            .order(savedOrder)
                            .productId(item.productId())
                            .productName(item.name())
                            .unitPrice(effectiveUnitPrice)
                            .quantity(item.quantity())
                            .lineTotal(lineTotal)
                            .bulkDiscountAmount(lineBulkSavings)
                            .appliedBulkRuleName(ruleName)
                            .build();
                })
                .toList();
        List<OrderLine> savedLines = orderLineRepository.saveAll(lines);
        return new SavedOrderWithLines(savedOrder, savedLines);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markCodCollected(Integer orderId, String collectedBy, java.time.LocalDateTime collectedAt) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (order.getCodCollectedAt() == null) {
            order.setCodCollectedAt(collectedAt != null ? collectedAt : java.time.LocalDateTime.now());
            order.setCodCollectedBy(collectedBy);
        }
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markConfirmed(Integer orderId, Integer paymentId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (isSettledOrderStatus(order.getStatus()) || order.getStatus() == OrderStatus.CANCELLED) {
            return order;
        }
        order.setStatus(OrderStatus.CONFIRMED);
        if (paymentId != null) {
            order.setPaymentId(paymentId);
        }
        order.setFailureReason(null);
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markPaymentFailed(Integer orderId, Integer paymentId, String failureReason) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (isSettledOrderStatus(order.getStatus()) || order.getStatus() == OrderStatus.CANCELLED) {
            return order;
        }
        order.setStatus(OrderStatus.PAYMENT_FAILED);
        if (paymentId != null) {
            order.setPaymentId(paymentId);
        }
        order.setFailureReason(truncate(failureReason, 500));
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order prepareRetry(Integer orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.PENDING);
        order.setFailureReason(null);
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order updateStatus(Integer orderId, OrderStatus status, String reason) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(status);
        if (reason != null && !reason.isBlank()) {
            order.setFailureReason(truncate(reason, 500));
        }
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markCancelledRefunded(
            Integer orderId,
            String reason,
            String refundId,
            BigDecimal refundAmount,
            java.time.LocalDateTime refundedAt
    ) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.CANCELLED);
        if (reason != null && !reason.isBlank()) {
            order.setFailureReason(truncate(reason, 500));
        }
        if (refundId != null && !refundId.isBlank()) {
            order.setRefundId(refundId);
        }
        if (refundAmount != null) {
            order.setRefundAmount(refundAmount);
        }
        order.setRefundStatus("REFUNDED");
        order.setRefundError(null);
        if (order.getRefundInitiatedAt() == null) {
            order.setRefundInitiatedAt(java.time.LocalDateTime.now());
        }
        order.setRefundedAt(refundedAt != null ? refundedAt : java.time.LocalDateTime.now());
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markRefundPendingOrProcessing(
            Integer orderId,
            String refundStatus,
            String refundId,
            BigDecimal refundAmount
    ) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return order;
        }
        if (refundId != null && !refundId.isBlank()) {
            order.setRefundId(refundId);
        }
        if (refundAmount != null) {
            order.setRefundAmount(refundAmount);
        }
        order.setRefundStatus(refundStatus);
        order.setRefundError(null);
        if (order.getRefundInitiatedAt() == null) {
            order.setRefundInitiatedAt(java.time.LocalDateTime.now());
        }
        return orderRepository.save(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markRefundFailed(Integer orderId, String refundError) {
        return markRefundFailed(orderId, refundError, false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order markRefundFailed(Integer orderId, String refundError, boolean clearRefundId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return order;
        }
        order.setRefundStatus("REFUND_FAILED");
        order.setRefundError(truncate(refundError, 500));
        if (clearRefundId) {
            order.setRefundId(null);
            order.setRefundAmount(null);
        }
        if (order.getRefundInitiatedAt() == null) {
            order.setRefundInitiatedAt(java.time.LocalDateTime.now());
        }
        return orderRepository.save(order);
    }

    private boolean isSettledOrderStatus(OrderStatus status) {
        return status == OrderStatus.CONFIRMED
                || status == OrderStatus.PROCESSING
                || status == OrderStatus.SHIPPED
                || status == OrderStatus.DELIVERED;
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }

    public record SavedOrderWithLines(Order order, List<OrderLine> lines) {}
}
