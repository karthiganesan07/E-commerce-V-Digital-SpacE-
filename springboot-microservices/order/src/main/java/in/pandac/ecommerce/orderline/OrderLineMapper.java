package in.pandac.ecommerce.orderline;

import in.pandac.ecommerce.order.Order;
import org.springframework.stereotype.Service;

@Service
public class OrderLineMapper {

    public OrderLine toOrderLine(OrderLineRequest request) {
        return OrderLine.builder()
                .id(request.id())
                .productId(request.productId())
                .order(
                        Order.builder()
                                .id(request.orderId())
                                .build()
                )
                .quantity(request.quantity())
                .build();
    }

    public OrderLineResponse toOrderLineResponse(OrderLine orderLine) {
        return new OrderLineResponse(
                orderLine.getId(),
                orderLine.getProductId(),
                orderLine.getProductName(),
                orderLine.getUnitPrice(),
                orderLine.getQuantity(),
                orderLine.getLineTotal(),
                orderLine.getBulkDiscountAmount() != null ? orderLine.getBulkDiscountAmount() : java.math.BigDecimal.ZERO,
                orderLine.getAppliedBulkRuleName()
        );
    }
}
