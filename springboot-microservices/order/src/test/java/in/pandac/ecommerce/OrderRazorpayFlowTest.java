package in.pandac.ecommerce;

import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.kafka.OrderProducer;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderMapper;
import in.pandac.ecommerce.order.OrderPersistenceHelper;
import in.pandac.ecommerce.order.OrderPersistenceHelper.SavedOrderWithLines;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderRequest;
import in.pandac.ecommerce.order.OrderResponse;
import in.pandac.ecommerce.order.OrderService;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineMapper;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.product.PurchaseRequest;
import in.pandac.ecommerce.product.PurchaseResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderRazorpayFlowTest {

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

    @Test
    void createOrder_withRazorpay_createsPendingOrderWithoutSimulatedPaymentProvider() {
        var customer = new CustomerResponse("cust-1", "Ada", "Lovelace", "ada@example.com",
                new CustomerResponse.AddressDto("Fleet St", "10", "EC4A"), "CUSTOMER");
        var items = List.of(new PurchaseRequest(1, 2));
        var purchased = List.of(new PurchaseResponse(1, "Keychron Q1", "Mech KB", new BigDecimal("1499.75"), 2));

        when(orderRepository.findByIdempotencyKey("idem-rzp-ord")).thenReturn(Optional.empty());
        when(downstreamGateway.findCustomerById("cust-1")).thenReturn(customer);
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(601);
            o.setCreatedDate(LocalDateTime.now());
            OrderLine line = OrderLine.builder()
                    .id(1).order(o).productId(1).productName("Keychron Q1")
                    .unitPrice(new BigDecimal("1499.75")).quantity(2).lineTotal(new BigDecimal("2999.50"))
                    .build();
            return new SavedOrderWithLines(o, List.of(line));
        });

        OrderResponse res = service.createOrder(
                new OrderRequest(null, null, null, PaymentMethod.RAZORPAY, "cust-1", items, null, null, false, "idem-rzp-ord"),
                "idem-rzp-ord",
                "cust-1",
                "CUSTOMER"
        );

        assertThat(res.id()).isEqualTo(601);
        assertThat(res.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(res.totalAmount()).isEqualByComparingTo("2999.50");
        assertThat(res.paymentMethod()).isEqualTo(PaymentMethod.RAZORPAY);
        verify(downstreamGateway, never()).processPayment(any(), any());
    }

    @Test
    void applyExternalPaymentResult_succeeded_confirmsOrderAndEmitsEvents() {
        Order pending = Order.builder()
                .id(601)
                .reference("ORD-RZP-601")
                .customerId("cust-1")
                .totalAmount(new BigDecimal("2999.50"))
                .subtotalAmount(new BigDecimal("2999.50"))
                .discountAmount(BigDecimal.ZERO)
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(OrderStatus.PENDING)
                .createdDate(LocalDateTime.now())
                .build();
        OrderLine line = OrderLine.builder()
                .id(11).order(pending).productId(1).productName("Keychron Q1")
                .unitPrice(new BigDecimal("1499.75")).quantity(2).lineTotal(new BigDecimal("2999.50"))
                .build();

        when(orderRepository.findById(601)).thenReturn(Optional.of(pending));
        when(orderLineRepository.findAllByOrderId(601)).thenReturn(List.of(line));
        when(persistenceHelper.markConfirmed(601, 77)).thenAnswer(inv -> {
            pending.setStatus(OrderStatus.CONFIRMED);
            pending.setPaymentId(77);
            return pending;
        });

        OrderResponse confirmed = service.applyExternalPaymentResult(601, "SUCCEEDED", 77, "Verified");

        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(confirmed.paymentId()).isEqualTo(77);
        var confirmCaptor = org.mockito.ArgumentCaptor.forClass(in.pandac.ecommerce.kafka.OrderConfirmation.class);
        verify(orderProducer).sendOrderConfirmation(confirmCaptor.capture());
        assertThat(confirmCaptor.getValue().customer()).isNotNull();
        assertThat(confirmCaptor.getValue().customer().id()).isEqualTo("cust-1");
        verify(orderProducer).sendOrderStatusUpdate(any());
    }

    @Test
    void applyExternalPaymentResult_failedAndRetry_usesUniqueSagaRestoreReferences() {
        Order order = Order.builder()
                .id(602)
                .reference("ORD-RZP-602")
                .customerId("cust-1")
                .totalAmount(new BigDecimal("1000.00"))
                .subtotalAmount(new BigDecimal("1000.00"))
                .discountAmount(BigDecimal.ZERO)
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(OrderStatus.PENDING)
                .build();
        OrderLine line = OrderLine.builder()
                .id(12).order(order).productId(5).productName("USB Hub")
                .unitPrice(new BigDecimal("1000.00")).quantity(1).lineTotal(new BigDecimal("1000.00"))
                .build();

        when(orderRepository.findById(602)).thenReturn(Optional.of(order));
        when(orderLineRepository.findAllByOrderId(602)).thenReturn(List.of(line));
        when(persistenceHelper.markPaymentFailed(eq(602), eq(80), any())).thenAnswer(inv -> {
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            order.setPaymentId(80);
            return order;
        });

        service.applyExternalPaymentResult(602, "FAILED", 80, "Attempt 1 failed");
        verify(downstreamGateway).restoreStock(eq("ORD-RZP-602#PAY-80"), any());

        when(persistenceHelper.prepareRetry(602)).thenAnswer(inv -> {
            order.setStatus(OrderStatus.PENDING);
            return order;
        });
        OrderResponse prepared = service.preparePayment(602, "cust-1", "CUSTOMER");
        assertThat(prepared.status()).isEqualTo(OrderStatus.PENDING);
        verify(downstreamGateway, times(1)).purchaseProducts(any());

        when(persistenceHelper.markPaymentFailed(eq(602), eq(81), any())).thenAnswer(inv -> {
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            order.setPaymentId(81);
            return order;
        });
        service.applyExternalPaymentResult(602, "FAILED", 81, "Attempt 2 failed");
        verify(downstreamGateway).restoreStock(eq("ORD-RZP-602#PAY-81"), any());
    }

    @Test
    void preparePayment_wrongCustomer_throwsForbidden() {
        Order order = Order.builder()
                .id(603)
                .reference("ORD-RZP-603")
                .customerId("cust-1")
                .status(OrderStatus.PENDING)
                .build();
        when(orderRepository.findById(603)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.preparePayment(603, "cust-other", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void orderPaymentStatus_remainsPaidWhenFailedResultArrivesAfterConfirmed_andNeverRefunds() {
        Order confirmed = Order.builder()
                .id(454)
                .reference("ORD-261222100230-FA83")
                .customerId("cust-1")
                .paymentId(505)
                .paymentMethod(PaymentMethod.RAZORPAY)
                .totalAmount(new BigDecimal("99.99"))
                .subtotalAmount(new BigDecimal("99.99"))
                .discountAmount(BigDecimal.ZERO)
                .status(OrderStatus.CONFIRMED)
                .refundStatus("NONE")
                .build();
        when(orderRepository.findById(454)).thenReturn(Optional.of(confirmed));
        when(orderLineRepository.findAllByOrderId(454)).thenReturn(List.of());

        OrderResponse res = service.applyExternalPaymentResult(454, "FAILED", 504, "International card blocked");

        assertThat(res.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(res.paymentStatus()).isEqualTo("PAID");
        assertThat(res.paymentId()).isEqualTo(505);
        verify(downstreamGateway, never()).restoreStock(any(), any());
        verify(downstreamGateway, never()).refundPayment(any(), any(), any(), any());
        verify(persistenceHelper, never()).markPaymentFailed(any(), any(), any());
    }

    @Test
    void derivePaymentStatusAndPersistenceGuards_coverAllGlobalOrderStates() {
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.PENDING, "NONE")).isEqualTo("PENDING");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.CONFIRMED, "NONE")).isEqualTo("PAID");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.PROCESSING, "NONE")).isEqualTo("PAID");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.SHIPPED, "NONE")).isEqualTo("PAID");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.DELIVERED, "NONE")).isEqualTo("PAID");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.PAYMENT_FAILED, "NONE")).isEqualTo("FAILED");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.CANCELLED, "NONE")).isEqualTo("UNPAID");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.CANCELLED, "REFUNDED")).isEqualTo("REFUNDED");
        assertThat(OrderMapper.derivePaymentStatus(OrderStatus.CONFIRMED, "REFUND_FAILED")).isEqualTo("REFUND_FAILED");

        OrderPersistenceHelper realHelper = new OrderPersistenceHelper(orderRepository, orderLineRepository);
        Order alreadyConfirmed = Order.builder()
                .id(454).status(OrderStatus.CONFIRMED).paymentId(505).build();
        when(orderRepository.findById(454)).thenReturn(Optional.of(alreadyConfirmed));

        Order unchangedFail = realHelper.markPaymentFailed(454, 504, "Late failure");
        assertThat(unchangedFail.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(unchangedFail.getPaymentId()).isEqualTo(505);
        assertThat(unchangedFail.getFailureReason()).isNull();

        Order unchangedConf = realHelper.markConfirmed(454, 506);
        assertThat(unchangedConf.getPaymentId()).isEqualTo(505);
        verify(orderRepository, never()).save(any());
    }
}
