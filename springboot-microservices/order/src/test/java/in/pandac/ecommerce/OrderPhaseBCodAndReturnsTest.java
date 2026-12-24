package in.pandac.ecommerce;

import in.pandac.ecommerce.cod.CodController;
import in.pandac.ecommerce.cod.CodEligibilityService;
import in.pandac.ecommerce.cod.CodPolicyProperties;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.invoice.BillingProperties;
import in.pandac.ecommerce.invoice.CreditNoteRepository;
import in.pandac.ecommerce.invoice.InternalBillingController;
import in.pandac.ecommerce.invoice.InvoicePdfRenderer;
import in.pandac.ecommerce.invoice.InvoiceRepository;
import in.pandac.ecommerce.invoice.InvoiceService;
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
import in.pandac.ecommerce.order.ShippingAddress;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineMapper;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteLineResponse;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteResponse;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import in.pandac.ecommerce.product.PurchaseRequest;
import in.pandac.ecommerce.product.PurchaseResponse;
import in.pandac.ecommerce.returns.ReturnController;
import in.pandac.ecommerce.returns.ReturnDtos.AdminDecisionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.CreateReturnRequest;
import in.pandac.ecommerce.returns.ReturnDtos.QcInspectionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.ReturnResponse;
import in.pandac.ecommerce.returns.ReturnDtos.SchedulePickupRequest;
import in.pandac.ecommerce.returns.ReturnEvidenceStorageService;
import in.pandac.ecommerce.returns.ReturnQcResult;
import in.pandac.ecommerce.returns.ReturnReason;
import in.pandac.ecommerce.returns.ReturnRequest;
import in.pandac.ecommerce.returns.ReturnRequestRepository;
import in.pandac.ecommerce.returns.ReturnResolution;
import in.pandac.ecommerce.returns.ReturnService;
import in.pandac.ecommerce.returns.ReturnStatus;
import in.pandac.ecommerce.returns.ReturnStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OrderPhaseBCodAndReturnsTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderLineRepository orderLineRepository;
    @Mock private OrderPersistenceHelper persistenceHelper;
    @Mock private DownstreamOrderGateway downstreamGateway;
    @Mock private OrderProducer orderProducer;
    @Mock private ReturnRequestRepository returnRepository;
    @Mock private ReturnStatusHistoryRepository historyRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private CreditNoteRepository creditNoteRepository;
    @Mock private ObjectProvider<CodEligibilityService> codProvider;

    private CodEligibilityService codEligibilityService;
    private OrderService orderService;
    private InvoiceService invoiceService;
    private ReturnService returnService;

    @BeforeEach
    void setUp() {
        CodPolicyProperties codProps = new CodPolicyProperties();
        codProps.setMinOrderAmount(new BigDecimal("199.00"));
        codProps.setMaxOrderAmount(new BigDecimal("50000.00"));
        codProps.setBlockedPinPrefixes(List.of("999"));
        codProps.setMaxActiveUnpaidCodOrdersPerCustomer(2);
        codEligibilityService = new CodEligibilityService(codProps, orderRepository);
        lenient().when(codProvider.getIfAvailable()).thenReturn(codEligibilityService);

        orderService = new OrderService(
                orderRepository,
                orderLineRepository,
                new OrderMapper(new OrderLineMapper()),
                persistenceHelper,
                downstreamGateway,
                orderProducer,
                codProvider,
                true
        );

        invoiceService = new InvoiceService(
                invoiceRepository, creditNoteRepository, orderRepository,
                orderLineRepository, downstreamGateway, new BillingProperties(),
                new InvoicePdfRenderer(), null
        );

        returnService = new ReturnService(
                returnRepository, historyRepository, orderRepository,
                orderLineRepository, downstreamGateway, invoiceService,
                null, 14, true
        );
    }

    @Test
    void unverifiedCustomerBlockedFromCheckout_verifiedBulkPlusCouponStacksCorrectly() {
        var unverified = new CustomerResponse("c-unv", "Un", "Verified", "u@gmail.com",
                new CustomerResponse.AddressDto("MG Rd", "1", "560001"), "CUSTOMER", false);
        when(downstreamGateway.findCustomerById("c-unv")).thenReturn(unverified);

        OrderRequest unvReq = new OrderRequest(null, null, new BigDecimal("500.00"), PaymentMethod.RAZORPAY,
                "c-unv", List.of(new PurchaseRequest(1, 1)), null, null, false, "k1", false);
        assertThatThrownBy(() -> orderService.createOrder(unvReq, null, "c-unv", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);

        // Verified customer with 10x product (base 500 -> bulk 400 -> 4000 subtotalAfterBulk -> 10% coupon -> 3600 total)
        var verified = new CustomerResponse("c-1", "Asha", "Rao", "asha@gmail.com",
                new CustomerResponse.AddressDto("MG Rd", "10", "560001"), "CUSTOMER", true);
        when(downstreamGateway.findCustomerById("c-1")).thenReturn(verified);
        when(orderRepository.findByIdempotencyKey("bulk-idem-1")).thenReturn(Optional.empty());
        var purchased = List.of(new PurchaseResponse(70, "Cat6 Cable", "LAN", new BigDecimal("500.00"), 10));
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(downstreamGateway.quoteBulkPricing(any())).thenReturn(new BulkQuoteResponse(
                new BigDecimal("5000.00"), new BigDecimal("1000.00"), new BigDecimal("4000.00"),
                List.of(new BulkQuoteLineResponse(70, 10, new BigDecimal("500.00"), new BigDecimal("400.00"),
                        new BigDecimal("100.00"), new BigDecimal("4000.00"), new BigDecimal("1000.00"), 2L, "Bulk 10+"))
        ));
        when(downstreamGateway.redeemCoupon("SAVE10", new BigDecimal("4000.00")))
                .thenReturn(new CouponValidationResponse(true, "SAVE10", "PERCENTAGE",
                        new BigDecimal("400.00"), new BigDecimal("3600.00"), "OK"));
        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased), any())).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(810);
            OrderLine line = OrderLine.builder()
                    .id(1).order(o).productId(70).productName("Cat6 Cable")
                    .unitPrice(new BigDecimal("400.00")).quantity(10)
                    .lineTotal(new BigDecimal("4000.00"))
                    .bulkDiscountAmount(new BigDecimal("1000.00"))
                    .appliedBulkRuleName("Bulk 10+")
                    .build();
            return new SavedOrderWithLines(o, List.of(line));
        });

        OrderResponse res = orderService.createOrder(new OrderRequest(
                null, null, new BigDecimal("3600.00"), PaymentMethod.RAZORPAY,
                "c-1", List.of(new PurchaseRequest(70, 10)), "SAVE10",
                null, false, "bulk-idem-1", false
        ), null, "c-1", "CUSTOMER");

        assertThat(res.subtotalAmount()).isEqualByComparingTo("5000.00");
        assertThat(res.bulkDiscountAmount()).isEqualByComparingTo("1000.00");
        assertThat(res.discountAmount()).isEqualByComparingTo("1400.00");
        assertThat(res.totalAmount()).isEqualByComparingTo("3600.00");
    }

    @Test
    void codPolicyCheckoutCancelBeforeCollectAndCollectInvoiceUnlock() {
        var prod = new ProductCatalogResponse(10, "SKU-10", "Mouse", "desc", 10,
                new BigDecimal("999.00"), 1, "Accessories", null, true);
        var giftCard = new ProductCatalogResponse(11, "GIFT-1", "E-Gift Card", "desc", 10,
                new BigDecimal("1000.00"), 99, "Gift Cards", null, true);

        // Policy rejections: blocked PIN 999001, amount too low, disallowed Gift Card, limit >= 2
        assertThat(codEligibilityService.evaluate(new BigDecimal("100.00"), "560001", "c-1", List.of(prod)).eligible()).isFalse();
        assertThat(codEligibilityService.evaluate(new BigDecimal("999.00"), "999001", "c-1", List.of(prod)).eligible()).isFalse();
        assertThat(codEligibilityService.evaluate(new BigDecimal("1000.00"), "560001", "c-1", List.of(giftCard)).eligible()).isFalse();

        when(orderRepository.countByCustomerIdAndPaymentMethodAndCodCollectedAtIsNullAndStatusNotIn(
                eq("c-1"), eq(PaymentMethod.COD), any())).thenReturn(2L);
        assertThat(codEligibilityService.evaluate(new BigDecimal("999.00"), "560001", "c-1", List.of(prod)).eligible()).isFalse();

        // Eligible COD placement
        when(orderRepository.countByCustomerIdAndPaymentMethodAndCodCollectedAtIsNullAndStatusNotIn(
                eq("c-1"), eq(PaymentMethod.COD), any())).thenReturn(0L);
        var verified = new CustomerResponse("c-1", "Asha", "Rao", "asha@gmail.com",
                new CustomerResponse.AddressDto("MG Rd", "10", "560001"), "CUSTOMER", true);
        when(downstreamGateway.findCustomerById("c-1")).thenReturn(verified);
        when(downstreamGateway.findProductById(10)).thenReturn(prod);
        var purchased = List.of(new PurchaseResponse(10, "Mouse", "desc", new BigDecimal("999.00"), 1));
        when(downstreamGateway.purchaseProducts(any())).thenReturn(purchased);
        when(persistenceHelper.savePendingOrder(any(Order.class), eq(purchased))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(820);
            return new SavedOrderWithLines(o, List.of(OrderLine.builder()
                    .id(2).order(o).productId(10).productName("Mouse")
                    .unitPrice(new BigDecimal("999.00")).quantity(1).lineTotal(new BigDecimal("999.00")).build()));
        });
        when(downstreamGateway.processPayment(any(), any())).thenReturn(new PaymentGatewayResponse(
                701, "COD-701", "PAY-cod-1", 820, "ORD-COD-1", "c-1", new BigDecimal("999.00"),
                PaymentMethod.COD, "PAYMENT_DUE_ON_DELIVERY", null, "CASH_ON_DELIVERY", LocalDateTime.now(), null
        ));
        Order confirmedCod = Order.builder()
                .id(820).reference("ORD-COD-1").customerId("c-1").paymentMethod(PaymentMethod.COD)
                .status(OrderStatus.CONFIRMED).codConfirmed(true).paymentId(701)
                .subtotalAmount(new BigDecimal("999.00")).discountAmount(BigDecimal.ZERO).totalAmount(new BigDecimal("999.00"))
                .shippingZipCode("560001").build();
        when(persistenceHelper.markConfirmed(820, 701)).thenReturn(confirmedCod);

        OrderResponse codOrder = orderService.createOrder(new OrderRequest(
                null, null, new BigDecimal("999.00"), PaymentMethod.COD, "c-1",
                List.of(new PurchaseRequest(10, 1)), null,
                new ShippingAddress("MG Rd", "10", "560001", "Asha Rao", "9876543210", "Bengaluru", "KA", "India", null),
                false, "cod-1", true
        ), null, "c-1", "CUSTOMER");

        assertThat(codOrder.paymentStatus()).isEqualTo("PAYMENT_DUE_ON_DELIVERY");

        // Uncollected COD order cannot issue invoice yet
        when(orderRepository.findById(820)).thenReturn(Optional.of(confirmedCod));
        assertThatThrownBy(() -> invoiceService.getOrCreateInvoicePdfForOrderInternal(820))
                .isInstanceOf(BusinessException.class);

        // Cancel uncollected COD cancels cleanly WITHOUT triggering monetary refund
        when(orderLineRepository.findAllByOrderId(820)).thenReturn(List.of(OrderLine.builder()
                .id(2).order(confirmedCod).productId(10).productName("Mouse").quantity(1).unitPrice(new BigDecimal("999.00")).build()));
        when(persistenceHelper.updateStatus(eq(820), eq(OrderStatus.CANCELLED), any())).thenReturn(confirmedCod);
        orderService.cancelOrder(820, "Changed mind", "c-1", "CUSTOMER");
        verify(downstreamGateway, never()).refundPayment(any(), any(), any(), any());
        verify(downstreamGateway).cancelCodPayment(eq(820), eq("c-1"), eq("CUSTOMER"), any());
        verify(downstreamGateway).restoreStock(eq("ORD-COD-1"), any());

        // Collecting COD unlocks paymentStatus = PAID and internal Invoice PDF
        Order collectedOrder = Order.builder()
                .id(821).reference("ORD-COD-2").customerId("c-1").paymentMethod(PaymentMethod.COD)
                .status(OrderStatus.DELIVERED).codConfirmed(true).codCollectedAt(LocalDateTime.now())
                .paymentId(702).subtotalAmount(new BigDecimal("999.00")).discountAmount(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("999.00")).build();
        when(orderRepository.findById(821)).thenReturn(Optional.of(collectedOrder));
        when(orderLineRepository.findAllByOrderId(821)).thenReturn(List.of(OrderLine.builder()
                .id(3).order(collectedOrder).productId(10).productName("Mouse")
                .quantity(1).unitPrice(new BigDecimal("999.00")).lineTotal(new BigDecimal("999.00")).build()));
        when(invoiceRepository.findByOrderId(821)).thenReturn(Optional.empty());
        when(invoiceRepository.saveAndFlush(any())).thenAnswer(inv -> {
            var i = (in.pandac.ecommerce.invoice.Invoice) inv.getArgument(0);
            i.setId(51L);
            return i;
        });
        lenient().when(creditNoteRepository.findAllByInvoiceIdOrderByIssuedDateDesc(any())).thenReturn(List.of());
        when(invoiceRepository.findById(51L)).thenAnswer(inv -> Optional.of(in.pandac.ecommerce.invoice.Invoice.builder()
                .id(51L).invoiceNumber("VDS-2026-00821").orderId(821).orderReference("ORD-COD-2").customerId("c-1")
                .subtotalAmount(new BigDecimal("999.00")).discountAmount(BigDecimal.ZERO)
                .taxableAmount(new BigDecimal("846.61")).gstRate(new BigDecimal("18.00"))
                .cgstAmount(new BigDecimal("76.19")).sgstAmount(new BigDecimal("76.20")).igstAmount(BigDecimal.ZERO)
                .totalTaxAmount(new BigDecimal("152.39")).grandTotal(new BigDecimal("999.00"))
                .currency("INR").supplyType("INTRA_STATE").taxInclusive(true).invoiceDate(LocalDateTime.now())
                .lines(List.of()).build()));

        var pdf = invoiceService.getOrCreateInvoicePdfForOrderInternal(821);
        assertThat(new String(pdf.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void returnsWorkflow_enforcesWindowOwnershipQuantity_andRestocksOnce(@TempDir Path tempDir) throws Exception {
        Order deliveredOrder = Order.builder()
                .id(950).reference("ORD-RET-1").customerId("c-1").paymentMethod(PaymentMethod.RAZORPAY)
                .status(OrderStatus.DELIVERED).paymentId(888).subtotalAmount(new BigDecimal("2000.00"))
                .discountAmount(BigDecimal.ZERO).totalAmount(new BigDecimal("2000.00"))
                .createdDate(LocalDateTime.now().minusDays(3))
                .lastModifiedDate(LocalDateTime.now().minusDays(2))
                .build();
        OrderLine line = OrderLine.builder()
                .id(101).order(deliveredOrder).productId(55).productName("Mechanical Keyboard")
                .unitPrice(new BigDecimal("1000.00")).quantity(2).lineTotal(new BigDecimal("2000.00")).build();

        when(orderRepository.findById(950)).thenReturn(Optional.of(deliveredOrder));
        when(orderLineRepository.findAllByOrderId(950)).thenReturn(List.of(line));
        when(returnRepository.findAllByOrderIdAndOrderLineId(950, 101)).thenReturn(List.of());
        when(returnRepository.save(any(ReturnRequest.class))).thenAnswer(inv -> {
            ReturnRequest r = inv.getArgument(0);
            if (r.getId() == null) r.setId(500L);
            return r;
        });

        // Foreign customer cannot create return on order #950
        assertThatThrownBy(() -> returnService.createReturn(
                new CreateReturnRequest(950, 101, 1, ReturnResolution.REFUND, ReturnReason.DEFECTIVE_OR_DAMAGED, "Broken key", null, null),
                null, "other-cust", "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);

        // Over-quantity rejected
        assertThatThrownBy(() -> returnService.createReturn(
                new CreateReturnRequest(950, 101, 3, ReturnResolution.REFUND, ReturnReason.DEFECTIVE_OR_DAMAGED, "Too many", null, null),
                null, "c-1", "CUSTOMER"
        )).isInstanceOf(BusinessException.class);

        ReturnResponse created = returnService.createReturn(
                new CreateReturnRequest(950, 101, 1, ReturnResolution.REFUND, ReturnReason.DEFECTIVE_OR_DAMAGED, "Broken spacebar", null, "ret-idem-1"),
                null, "c-1", "CUSTOMER"
        );
        assertThat(created.status()).isEqualTo(ReturnStatus.REQUESTED);
        assertThat(created.refundAmount()).isEqualByComparingTo("1000.00");

        ReturnRequest entity = ReturnRequest.builder()
                .id(500L).rmaNumber(created.rmaNumber()).orderId(950).orderReference("ORD-RET-1")
                .orderLineId(101).productId(55).productName("Mechanical Keyboard")
                .customerId("c-1").quantity(1).refundAmount(new BigDecimal("1000.00"))
                .resolutionType(ReturnResolution.REFUND).reasonCode(ReturnReason.DEFECTIVE_OR_DAMAGED)
                .status(ReturnStatus.REQUESTED).qcResult(ReturnQcResult.PENDING).stockRestored(false).build();
        when(returnRepository.findById(500L)).thenReturn(Optional.of(entity));

        returnService.approve(500L, new AdminDecisionRequest("Approved for pickup"), "admin-1", "ADMIN");
        ReturnResponse picked = returnService.schedulePickup(500L, new SchedulePickupRequest("BlueDart", LocalDateTime.now().plusDays(1), null), "admin-1", "ADMIN");
        assertThat(picked.pickupLabel()).contains(created.rmaNumber());
        returnService.markItemReceived(500L, null, "admin-1", "ADMIN");
        ReturnResponse qcPassed = returnService.inspectQc(500L, new QcInspectionRequest(true, "Verified defect"), "admin-1", "ADMIN");
        assertThat(qcPassed.status()).isEqualTo(ReturnStatus.QC_PASSED);
        assertThat(qcPassed.stockRestored()).isTrue();
        verify(downstreamGateway, times(1)).restoreStock(eq("RMA-" + created.rmaNumber()), any());

        when(downstreamGateway.refundPayment(eq(888), any(), eq("admin-1"), eq("ADMIN"))).thenReturn(
                new PaymentGatewayResponse(888, "TX-888", "k", 950, "ORD-RET-1", "c-1",
                        new BigDecimal("1000.00"), PaymentMethod.RAZORPAY, "REFUNDED", null, "RAZORPAY",
                        LocalDateTime.now(), LocalDateTime.now(),
                        "rfnd_ret_500", new BigDecimal("1000.00"), "PROCESSED", null, LocalDateTime.now())
        );

        ReturnResponse completed = returnService.completeRefund(500L, "admin-1", "ADMIN");
        assertThat(completed.status()).isEqualTo(ReturnStatus.COMPLETED);
        assertThat(completed.refundReferenceId()).isEqualTo("rfnd_ret_500");

        // Re-running refund completion is idempotent — no double refund!
        returnService.completeRefund(500L, "admin-1", "ADMIN");
        verify(downstreamGateway, times(1)).refundPayment(eq(888), any(), eq("admin-1"), eq("ADMIN"));

        // Evidence magic-byte validation
        ReturnEvidenceStorageService storage = new ReturnEvidenceStorageService(tempDir.toString(), 5_242_880L);
        byte[] validJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 1, 2, 3, 4, 5, 6, 7};
        var uploaded = storage.store(new MockMultipartFile("file", "defect.jpg", "image/jpeg", validJpeg));
        assertThat(uploaded.url()).startsWith("/api/v1/returns/evidence/");

        assertThatThrownBy(() -> storage.store(
                new MockMultipartFile("file", "bad.exe", "application/octet-stream", "MZ_EXECUTABLE_BYTES".getBytes())
        )).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> storage.load("../secret.txt"))
                .isInstanceOf(BusinessException.class);

        // MockMvc RBAC check on ReturnController + CodController + InternalBillingController
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new ReturnController(returnService, storage),
                        new CodController(codEligibilityService, downstreamGateway),
                        new InternalBillingController(invoiceService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(post("/api/v1/returns/admin/500/approve")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
