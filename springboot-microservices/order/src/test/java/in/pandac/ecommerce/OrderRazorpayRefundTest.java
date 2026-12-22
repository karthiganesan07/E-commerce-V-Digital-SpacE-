package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.kafka.OrderProducer;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderMapper;
import in.pandac.ecommerce.order.OrderPersistenceHelper;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderResponse;
import in.pandac.ecommerce.order.OrderService;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineMapper;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderRazorpayRefundTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderLineRepository orderLineRepository;
    @Mock
    private OrderPersistenceHelper persistenceHelper;
    @Mock
    private DownstreamOrderGateway downstreamGateway;
    @Mock
    private OrderProducer orderProducer;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(
                orderRepository,
                orderLineRepository,
                new OrderMapper(new OrderLineMapper()),
                persistenceHelper,
                downstreamGateway,
                orderProducer
        );
    }

    private Order sampleOrder(OrderStatus status) {
        return Order.builder()
                .id(405)
                .reference("ORD-405")
                .customerId("cust-1")
                .paymentId(457)
                .paymentMethod(PaymentMethod.RAZORPAY)
                .totalAmount(new BigDecimal("79.99"))
                .subtotalAmount(new BigDecimal("79.99"))
                .discountAmount(BigDecimal.ZERO)
                .status(status)
                .refundStatus("NONE")
                .build();
    }

    private OrderLine sampleLine(Order order) {
        return OrderLine.builder()
                .id(1).order(order).productId(51).productName("Compact KB")
                .unitPrice(new BigDecimal("79.99")).quantity(1).lineTotal(new BigDecimal("79.99"))
                .build();
    }

    @Test
    void cancelOrder_refundConfirmed_refundsBeforeRestoringStockAndMarksCancelled() {
        Order order = sampleOrder(OrderStatus.CONFIRMED);
        when(orderRepository.findById(405)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(405)).thenReturn(List.of(sampleLine(order)));
        when(downstreamGateway.refundPayment(457, "Cancelled by customer", "cust-1", "CUSTOMER")).thenReturn(
                new PaymentGatewayResponse(457, "pay_457", null, 405, "ORD-405", "cust-1",
                        new BigDecimal("79.99"), PaymentMethod.RAZORPAY, "REFUNDED", "Cancelled by customer",
                        "RAZORPAY", LocalDateTime.now(), LocalDateTime.now(),
                        "rfnd_457", new BigDecimal("79.99"), "PROCESSED", null, LocalDateTime.now())
        );
        when(persistenceHelper.markCancelledRefunded(eq(405), eq("Cancelled by customer"), eq("rfnd_457"), eq(new BigDecimal("79.99")), any()))
                .thenAnswer(inv -> {
                    order.setStatus(OrderStatus.CANCELLED);
                    order.setRefundStatus("REFUNDED");
                    order.setRefundId("rfnd_457");
                    return order;
                });

        OrderResponse res = service.cancelOrder(405, "Cancelled by customer", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(res.refundStatus()).isEqualTo("REFUNDED");
        assertThat(res.refundId()).isEqualTo("rfnd_457");
        InOrder io = inOrder(downstreamGateway);
        io.verify(downstreamGateway).refundPayment(457, "Cancelled by customer", "cust-1", "CUSTOMER");
        io.verify(downstreamGateway).restoreStock(eq("ORD-405"), any());
    }

    @Test
    void cancelOrder_refundPending_doesNotRestoreStockAndDoesNotMarkCancelled() {
        Order order = sampleOrder(OrderStatus.CONFIRMED);
        when(orderRepository.findById(405)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(405)).thenReturn(List.of(sampleLine(order)));
        when(downstreamGateway.refundPayment(457, "Cancel", "cust-1", "CUSTOMER")).thenReturn(
                new PaymentGatewayResponse(457, "pay_457", null, 405, "ORD-405", "cust-1",
                        new BigDecimal("79.99"), PaymentMethod.RAZORPAY, "REFUND_PENDING", "Cancel",
                        "RAZORPAY", LocalDateTime.now(), null,
                        "rfnd_pend", new BigDecimal("79.99"), "PENDING", null, LocalDateTime.now())
        );
        when(persistenceHelper.markRefundPendingOrProcessing(405, "REFUND_PENDING", "rfnd_pend", new BigDecimal("79.99")))
                .thenAnswer(inv -> {
                    order.setRefundStatus("REFUND_PENDING");
                    order.setRefundId("rfnd_pend");
                    return order;
                });

        OrderResponse res = service.cancelOrder(405, "Cancel", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(res.refundStatus()).isEqualTo("REFUND_PENDING");
        assertThat(res.refundId()).isEqualTo("rfnd_pend");
        verify(downstreamGateway, never()).restoreStock(any(), any());
        verify(persistenceHelper, never()).markCancelledRefunded(any(), any(), any(), any(), any());
    }

    @Test
    void cancelOrder_refundFailed_persistsRefundFailedAndNeverRestoresStock() {
        Order order = sampleOrder(OrderStatus.CONFIRMED);
        when(orderRepository.findById(405)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(405)).thenReturn(List.of(sampleLine(order)));
        when(downstreamGateway.refundPayment(457, "Cancel", "cust-1", "CUSTOMER"))
                .thenThrow(new BusinessException("Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent"));

        assertThatThrownBy(() -> service.cancelOrder(405, "Cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class);

        verify(persistenceHelper).markRefundFailed(405, "Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent");
        verify(downstreamGateway, never()).restoreStock(any(), any());
        verify(persistenceHelper, never()).markCancelledRefunded(any(), any(), any(), any(), any());
    }

    @Test
    void cancelOrder_alreadyCancelledOrUnauthorized_isProtected() {
        Order cancelled = sampleOrder(OrderStatus.CANCELLED);
        when(orderRepository.findById(405)).thenReturn(Optional.of(cancelled));
        when(orderLineRepository.findAllByOrderId(405)).thenReturn(List.of());

        OrderResponse replay = service.cancelOrder(405, "Again", "cust-1", "CUSTOMER");
        assertThat(replay.status()).isEqualTo(OrderStatus.CANCELLED);
        verify(downstreamGateway, never()).refundPayment(any(), any(), any(), any());
        verify(downstreamGateway, never()).restoreStock(any(), any());

        assertThatThrownBy(() -> service.cancelOrder(405, "Steal", "other-user", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void applyExternalPaymentResult_refundedWebhook_restoresStockAndMarksCancelled() {
        Order order = sampleOrder(OrderStatus.CONFIRMED);
        when(orderRepository.findById(405)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(405)).thenReturn(List.of(sampleLine(order)));
        when(persistenceHelper.markCancelledRefunded(eq(405), any(), eq("rfnd_wh_9"), eq(new BigDecimal("79.99")), any()))
                .thenAnswer(inv -> {
                    order.setStatus(OrderStatus.CANCELLED);
                    order.setRefundStatus("REFUNDED");
                    order.setRefundId("rfnd_wh_9");
                    return order;
                });

        OrderResponse res = service.applyExternalPaymentResult(405, "REFUNDED", 457, "rfnd_wh_9");

        assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(res.refundStatus()).isEqualTo("REFUNDED");
        verify(downstreamGateway).restoreStock(eq("ORD-405"), any());
        verify(orderProducer).sendOrderStatusUpdate(any());
    }

    @Test
    void cancelOrder_refundFailedAndPaymentClearedStaleRefundId_clearsOrderRefundId() {
        Order order = sampleOrder(OrderStatus.CONFIRMED);
        order.setId(406);
        order.setPaymentId(458);
        order.setRefundStatus("REFUND_FAILED");
        order.setRefundId("rfnd_phantom_406");
        order.setRefundAmount(new BigDecimal("99.99"));
        when(orderRepository.findById(406)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(406)).thenReturn(List.of(sampleLine(order)));
        when(downstreamGateway.refundPayment(458, "Cancel", "cust-1", "CUSTOMER"))
                .thenThrow(new BusinessException("Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent"));
        when(downstreamGateway.findPaymentByIdSafely(458, "cust-1", "CUSTOMER")).thenReturn(
                new PaymentGatewayResponse(458, "pay_458", null, 406, "ORD-406", "cust-1",
                        new BigDecimal("99.99"), PaymentMethod.RAZORPAY, "REFUND_FAILED", "Cancel",
                        "RAZORPAY", LocalDateTime.now(), null,
                        null, null, "FAILED", "BAD_REQUEST_ERROR:invalid request sent", LocalDateTime.now())
        );

        assertThatThrownBy(() -> service.cancelOrder(406, "Cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class);

        verify(persistenceHelper).markRefundFailed(406, "Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent", true);
        verify(downstreamGateway, never()).restoreStock(any(), any());
    }
}
