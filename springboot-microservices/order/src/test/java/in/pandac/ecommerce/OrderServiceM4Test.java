package in.pandac.ecommerce;

import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.DownstreamUnavailableException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.PaymentDeclinedException;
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
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceM4Test {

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
    void createOrder_withCoupon_computesAuthoritativeServerTotalAndConfirms() {
        var customer = new CustomerResponse("cust-1", "Ada", "Lovelace", "ada@example.com",
                new CustomerResponse.AddressDto("Fleet St", "10", "EC4A"), "CUSTOMER");
        var items = List.of(new PurchaseRequest(1, 2));
        var purchased = List.of(new PurchaseResponse(1, "Keychron Q1", "Mech KB", new BigDecimal("100.00"), 2));

        when(orderRepository.findByIdempotencyKey("idem-ok")).thenReturn(Optional.empty());
        when(downstreamGateway.findCustomerById("cust-1")).thenReturn(customer);
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(downstreamGateway.redeemCoupon("WELCOME10", new BigDecimal("200.00")))
                .thenReturn(new CouponValidationResponse(true, "WELCOME10", "PERCENTAGE",
                        new BigDecimal("20.00"), new BigDecimal("180.00"), "Applied"));

        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(501);
            o.setCreatedDate(LocalDateTime.now());
            OrderLine line = OrderLine.builder()
                    .id(1).order(o).productId(1).productName("Keychron Q1")
                    .unitPrice(new BigDecimal("100.00")).quantity(2).lineTotal(new BigDecimal("200.00"))
                    .build();
            return new SavedOrderWithLines(o, List.of(line));
        });

        when(downstreamGateway.processPayment(any(), any())).thenReturn(
                new PaymentGatewayResponse(99, "TX-99", "PAY-idem-ok", 501, "ORD-TEST",
                        "cust-1", new BigDecimal("180.00"), PaymentMethod.CREDIT_CARD, "SUCCEEDED", null, "SIMULATED", LocalDateTime.now(), null)
        );
        when(persistenceHelper.markConfirmed(501, 99)).thenAnswer(inv -> Order.builder()
                .id(501).reference("ORD-TEST").subtotalAmount(new BigDecimal("200.00"))
                .discountAmount(new BigDecimal("20.00")).couponCode("WELCOME10")
                .totalAmount(new BigDecimal("180.00")).status(OrderStatus.CONFIRMED)
                .paymentId(99).customerId("cust-1").paymentMethod(PaymentMethod.CREDIT_CARD)
                .createdDate(LocalDateTime.now()).build());

        var req = new OrderRequest(null, "ORD-TEST", new BigDecimal("1.00"), PaymentMethod.CREDIT_CARD,
                null, items, "WELCOME10", null, false, null);

        OrderResponse res = service.createOrder(req, "idem-ok", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(res.subtotalAmount()).isEqualByComparingTo("200.00");
        assertThat(res.discountAmount()).isEqualByComparingTo("20.00");
        assertThat(res.totalAmount()).isEqualByComparingTo("180.00");
        assertThat(res.orderLines()).hasSize(1);
        assertThat(res.orderLines().get(0).productName()).isEqualTo("Keychron Q1");
        verify(orderProducer).sendOrderConfirmation(any());
        verify(downstreamGateway, never()).restoreStock(any(), any());
    }

    @Test
    void createOrder_paymentDeclined_restoresStockAndMarksPaymentFailed() {
        var customer = new CustomerResponse("cust-1", "Ada", "Lovelace", "ada@example.com");
        var items = List.of(new PurchaseRequest(5, 3));
        var purchased = List.of(new PurchaseResponse(5, "Desk Mat", "Wool mat", new BigDecimal("40.00"), 3));

        when(downstreamGateway.findCustomerById("cust-1")).thenReturn(customer);
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(502);
            return new SavedOrderWithLines(o, List.of());
        });
        when(downstreamGateway.processPayment(any(), any())).thenReturn(
                new PaymentGatewayResponse(100, "TX-FAIL", null, 502, "ORD-FAIL",
                        "cust-1", new BigDecimal("120.00"), PaymentMethod.VISA, "FAILED",
                        "Simulated payment gateway decline triggered for testing.", "SIMULATED", LocalDateTime.now(), null)
        );

        var req = new OrderRequest(null, "ORD-FAIL", null, PaymentMethod.VISA,
                null, items, null, null, true, null);

        assertThatThrownBy(() -> service.createOrder(req, null, "cust-1", "CUSTOMER"))
                .isInstanceOf(PaymentDeclinedException.class)
                .hasMessageContaining("Restored".toLowerCase());

        verify(downstreamGateway).restoreStock(eq("ORD-FAIL"), any());
        verify(persistenceHelper).markPaymentFailed(eq(502), eq(100), any());
        verify(orderProducer, never()).sendOrderConfirmation(any());
    }

    @Test
    void createOrder_paymentServiceUnavailable_compensatesStockAndThrows503() {
        var customer = new CustomerResponse("cust-1", "Ada", "Lovelace", "ada@example.com");
        var items = List.of(new PurchaseRequest(5, 1));
        var purchased = List.of(new PurchaseResponse(5, "Desk Mat", "Wool mat", new BigDecimal("40.00"), 1));

        when(downstreamGateway.findCustomerById("cust-1")).thenReturn(customer);
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(503);
            return new SavedOrderWithLines(o, List.of());
        });
        when(downstreamGateway.processPayment(any(), any()))
                .thenThrow(new DownstreamUnavailableException("Payment service is temporarily unavailable."));

        var req = new OrderRequest(null, "ORD-CB", null, PaymentMethod.CREDIT_CARD,
                null, items, null, null, false, null);

        assertThatThrownBy(() -> service.createOrder(req, null, "cust-1", "CUSTOMER"))
                .isInstanceOf(DownstreamUnavailableException.class);

        verify(downstreamGateway).restoreStock(eq("ORD-CB"), any());
        verify(persistenceHelper).markPaymentFailed(eq(503), eq(null), any());
        verify(orderProducer, never()).sendOrderConfirmation(any());
    }

    @Test
    void createOrder_duplicateIdempotencyKey_returnsExistingWithoutDownstreamCalls() {
        Order existing = Order.builder()
                .id(600).reference("ORD-600").idempotencyKey("dup-ord-key")
                .totalAmount(new BigDecimal("99.00")).status(OrderStatus.CONFIRMED)
                .customerId("cust-1").paymentMethod(PaymentMethod.PAYPAL).build();
        when(orderRepository.findByIdempotencyKey("dup-ord-key")).thenReturn(Optional.of(existing));
        when(orderLineRepository.findAllByOrderId(600)).thenReturn(List.of());

        var req = new OrderRequest(null, null, null, PaymentMethod.PAYPAL,
                null, List.of(new PurchaseRequest(1, 1)), null, null, false, null);

        OrderResponse res = service.createOrder(req, "dup-ord-key", "cust-1", "CUSTOMER");

        assertThat(res.id()).isEqualTo(600);
        verify(downstreamGateway, never()).purchaseProducts(any());
        verify(downstreamGateway, never()).processPayment(any(), any());
    }

    @Test
    void createOrder_customerSpoofingAnotherId_throwsForbidden() {
        var req = new OrderRequest(null, null, null, PaymentMethod.CREDIT_CARD,
                "victim-id", List.of(new PurchaseRequest(1, 1)), null, null, false, null);

        assertThatThrownBy(() -> service.createOrder(req, null, "attacker-id", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cancelOrder_confirmedOrder_restoresStockAndRefundsPayment() {
        Order existing = Order.builder()
                .id(700).reference("ORD-700").status(OrderStatus.CONFIRMED)
                .customerId("cust-1").paymentId(300).totalAmount(new BigDecimal("50.00")).build();
        OrderLine line = OrderLine.builder().id(1).order(existing).productId(1).quantity(2).build();
        when(orderRepository.findById(700)).thenReturn(Optional.of(existing));
        when(orderLineRepository.findAllByOrderId(700)).thenReturn(List.of(line));
        when(downstreamGateway.refundPayment(300, "Changed mind", "cust-1", "CUSTOMER")).thenReturn(
                new PaymentGatewayResponse(300, "TX-300", null, 700, "ORD-700", "cust-1",
                        new BigDecimal("50.00"), PaymentMethod.CREDIT_CARD, "REFUNDED", "Changed mind",
                        "SIMULATED", LocalDateTime.now(), LocalDateTime.now(),
                        "REF-300", new BigDecimal("50.00"), "PROCESSED", null, LocalDateTime.now())
        );
        when(persistenceHelper.markCancelledRefunded(eq(700), eq("Changed mind"), eq("REF-300"), eq(new BigDecimal("50.00")), any()))
                .thenReturn(Order.builder().id(700).reference("ORD-700").status(OrderStatus.CANCELLED)
                        .refundStatus("REFUNDED").refundId("REF-300").refundAmount(new BigDecimal("50.00"))
                        .customerId("cust-1").paymentId(300).totalAmount(new BigDecimal("50.00")).build());

        OrderResponse res = service.cancelOrder(700, "Changed mind", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(res.refundStatus()).isEqualTo("REFUNDED");
        var orderCheck = org.mockito.Mockito.inOrder(downstreamGateway);
        orderCheck.verify(downstreamGateway).refundPayment(eq(300), eq("Changed mind"), eq("cust-1"), eq("CUSTOMER"));
        orderCheck.verify(downstreamGateway).restoreStock(eq("ORD-700"), any());
    }

    @Test
    void updateStatus_invalidTransition_throwsBusinessException() {
        Order delivered = Order.builder()
                .id(701).reference("ORD-701").status(OrderStatus.DELIVERED).customerId("cust-1").build();
        when(orderRepository.findById(701)).thenReturn(Optional.of(delivered));
        when(orderLineRepository.findAllByOrderId(701)).thenReturn(List.of());

        assertThatThrownBy(() -> service.updateStatus(701, OrderStatus.PROCESSING, "Revert"))
                .isInstanceOf(BusinessException.class);
    }
}
