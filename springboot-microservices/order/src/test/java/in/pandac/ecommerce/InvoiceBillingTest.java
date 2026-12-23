package in.pandac.ecommerce;

import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.invoice.BillingProperties;
import in.pandac.ecommerce.invoice.CreditNote;
import in.pandac.ecommerce.invoice.CreditNoteRepository;
import in.pandac.ecommerce.invoice.GstCalculator;
import in.pandac.ecommerce.invoice.Invoice;
import in.pandac.ecommerce.invoice.InvoiceLine;
import in.pandac.ecommerce.invoice.InvoiceController;
import in.pandac.ecommerce.invoice.InvoiceDtos.CreditNoteResponse;
import in.pandac.ecommerce.invoice.InvoiceDtos.GstBreakdown;
import in.pandac.ecommerce.invoice.InvoiceDtos.InvoiceResponse;
import in.pandac.ecommerce.invoice.InvoicePdfRenderer;
import in.pandac.ecommerce.invoice.InvoiceRepository;
import in.pandac.ecommerce.invoice.InvoiceService;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceBillingTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private CreditNoteRepository creditNoteRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private OrderLineRepository orderLineRepository;
    @Mock private DownstreamOrderGateway downstreamGateway;

    private BillingProperties billingProperties;
    private InvoicePdfRenderer pdfRenderer;
    private InvoiceService invoiceService;
    private InvoiceController invoiceController;

    @BeforeEach
    void setUp() {
        billingProperties = new BillingProperties();
        billingProperties.setSellerName("V DigitaL SpacE");
        billingProperties.setSellerGstin("");
        billingProperties.setSellerAddress("");
        billingProperties.setSellerState("");
        billingProperties.setSellerStateCode("");
        billingProperties.setSellerEmail("");
        billingProperties.setDefaultGstRate(new BigDecimal("18.00"));
        billingProperties.setTaxInclusive(true);
        billingProperties.setDefaultSupplyType("INTRA_STATE");

        pdfRenderer = new InvoicePdfRenderer();
        invoiceService = new InvoiceService(
                invoiceRepository,
                creditNoteRepository,
                orderRepository,
                orderLineRepository,
                downstreamGateway,
                billingProperties,
                pdfRenderer,
                null
        );
        invoiceController = new InvoiceController(invoiceService);

        lenient().when(creditNoteRepository.findAllByInvoiceIdOrderByIssuedDateDesc(any())).thenReturn(List.of());
        lenient().when(creditNoteRepository.findAllByInvoiceIdInOrderByIssuedDateDesc(anyCollection())).thenReturn(List.of());
        lenient().when(creditNoteRepository.findAllByOrderIdOrderByIssuedDateDesc(any())).thenReturn(List.of());
    }

    private Order sampleOrder(int id, OrderStatus status, String refundStatus, String refundId, BigDecimal refundAmount) {
        return Order.builder()
                .id(id)
                .reference("ORD-261222-TEST" + id)
                .customerId("cust-101")
                .subtotalAmount(new BigDecimal("1180.00"))
                .discountAmount(new BigDecimal("180.00"))
                .couponCode("WELCOME180")
                .totalAmount(new BigDecimal("1000.00"))
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(status)
                .refundStatus(refundStatus)
                .refundId(refundId)
                .refundAmount(refundAmount)
                .refundedAt("REFUNDED".equals(refundStatus) ? LocalDateTime.of(2026, 12, 22, 11, 30) : null)
                .shippingStreet("MG Road")
                .shippingHouseNumber("42")
                .shippingZipCode("600001")
                .createdDate(LocalDateTime.of(2026, 12, 22, 10, 0))
                .build();
    }

    private List<OrderLine> sampleLines(Order order) {
        return List.of(
                OrderLine.builder()
                        .id(1)
                        .order(order)
                        .productId(10)
                        .productName("Mechanical Keyboard")
                        .unitPrice(new BigDecimal("700.00"))
                        .quantity(1)
                        .lineTotal(new BigDecimal("700.00"))
                        .build(),
                OrderLine.builder()
                        .id(2)
                        .order(order)
                        .productId(20)
                        .productName("USB-C Docking Hub")
                        .unitPrice(new BigDecimal("480.00"))
                        .quantity(1)
                        .lineTotal(new BigDecimal("480.00"))
                        .build()
        );
    }

    @Test
    void gstCalculator_handlesIntraStateInterStateInclusiveExclusiveAndZeroDrift() {
        GstBreakdown intraInc = GstCalculator.calculate(new BigDecimal("1180.00"), new BigDecimal("18"), true, "INTRA_STATE");
        assertThat(intraInc.taxableAmount()).isEqualByComparingTo("1000.00");
        assertThat(intraInc.cgstAmount()).isEqualByComparingTo("90.00");
        assertThat(intraInc.sgstAmount()).isEqualByComparingTo("90.00");
        assertThat(intraInc.igstAmount()).isEqualByComparingTo("0.00");
        assertThat(intraInc.totalTaxAmount()).isEqualByComparingTo("180.00");
        assertThat(intraInc.grandTotal()).isEqualByComparingTo("1180.00");

        GstBreakdown interExc = GstCalculator.calculate(new BigDecimal("1000.00"), new BigDecimal("18"), false, "INTER_STATE");
        assertThat(interExc.taxableAmount()).isEqualByComparingTo("1000.00");
        assertThat(interExc.cgstAmount()).isEqualByComparingTo("0.00");
        assertThat(interExc.sgstAmount()).isEqualByComparingTo("0.00");
        assertThat(interExc.igstAmount()).isEqualByComparingTo("180.00");
        assertThat(interExc.grandTotal()).isEqualByComparingTo("1180.00");

        // Odd paisa split maintains exact parity
        GstBreakdown odd = GstCalculator.calculate(new BigDecimal("99.99"), new BigDecimal("18"), true, "INTRA_STATE");
        assertThat(odd.cgstAmount().add(odd.sgstAmount())).isEqualByComparingTo(odd.totalTaxAmount());
        assertThat(odd.taxableAmount().add(odd.totalTaxAmount())).isEqualByComparingTo("99.99");
    }

    @Test
    void generateInvoice_forPaidOrder_omitsBlankGstinAndPersistsZeroDriftLines() {
        Order order = sampleOrder(410, OrderStatus.CONFIRMED, "NONE", null, null);
        when(orderRepository.findById(410)).thenReturn(Optional.of(order));
        when(invoiceRepository.findByOrderId(410)).thenReturn(Optional.empty());
        when(orderLineRepository.findAllByOrderId(410)).thenReturn(sampleLines(order));
        when(downstreamGateway.findCustomerById("cust-101"))
                .thenReturn(new CustomerResponse("cust-101", "Asha", "Rao", "asha@example.com"));
        when(downstreamGateway.findProductById(10))
                .thenReturn(new ProductCatalogResponse(10, "SKU-KB-01", "Mechanical Keyboard", "desc", 5, new BigDecimal("700.00"), 1, "Keyboards", null, true));
        when(downstreamGateway.findProductById(20))
                .thenReturn(new ProductCatalogResponse(20, "SKU-HUB-02", "USB-C Docking Hub", "desc", 8, new BigDecimal("480.00"), 2, "Hubs", null, true));
        when(invoiceRepository.saveAndFlush(any(Invoice.class))).thenAnswer(inv -> {
            Invoice entity = inv.getArgument(0);
            entity.setId(55L);
            return entity;
        });

        InvoiceResponse resp = invoiceService.getOrCreateInvoice(410, "cust-101", "CUSTOMER");

        assertThat(resp.invoiceNumber()).isEqualTo("VDS-INV-2026-00410");
        assertThat(resp.sellerName()).isEqualTo("V DigitaL SpacE");
        assertThat(resp.sellerGstin()).isNull();
        assertThat(resp.sellerAddress()).isNull();
        assertThat(resp.sellerState()).isNull();
        assertThat(resp.sellerEmail()).isNull();
        assertThat(resp.customerName()).isEqualTo("Asha Rao");
        assertThat(resp.paymentStatus()).isEqualTo("PAID");
        assertThat(resp.grandTotal()).isEqualByComparingTo("1000.00");
        assertThat(resp.cgstAmount().add(resp.sgstAmount())).isEqualByComparingTo(resp.totalTaxAmount());
        assertThat(resp.taxableAmount().add(resp.totalTaxAmount())).isEqualByComparingTo(resp.grandTotal());
        assertThat(resp.lines()).hasSize(2);
        assertThat(resp.lines().get(0).sku()).isEqualTo("SKU-KB-01");

        BigDecimal linesTaxableSum = resp.lines().stream().map(l -> l.taxableAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(linesTaxableSum).isEqualByComparingTo(resp.taxableAmount());
    }

    @Test
    void generateInvoice_blockedForPendingPaymentFailedAndUnrefundedCancelled() {
        for (OrderStatus bad : List.of(OrderStatus.PENDING, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED)) {
            Order order = sampleOrder(420, bad, "NONE", null, null);
            when(orderRepository.findById(420)).thenReturn(Optional.of(order));
            assertThatThrownBy(() -> invoiceService.getOrCreateInvoice(420, "cust-101", "CUSTOMER"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getMsg())
                    .asString()
                    .contains("paid orders");
        }
        verify(invoiceRepository, never()).saveAndFlush(any());
    }

    @Test
    void generateInvoice_isIdempotentAndPreventsDuplicateInvoicePerOrder() {
        Order order = sampleOrder(430, OrderStatus.DELIVERED, "NONE", null, null);
        Invoice saved = Invoice.builder()
                .id(77L)
                .invoiceNumber("VDS-INV-2026-00430")
                .orderId(430)
                .orderReference(order.getReference())
                .customerId("cust-101")
                .sellerName("V DigitaL SpacE")
                .supplyType("INTRA_STATE")
                .currency("INR")
                .subtotalAmount(new BigDecimal("1000.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxableAmount(new BigDecimal("847.46"))
                .gstRate(new BigDecimal("18.00"))
                .cgstAmount(new BigDecimal("76.27"))
                .sgstAmount(new BigDecimal("76.27"))
                .igstAmount(BigDecimal.ZERO)
                .totalTaxAmount(new BigDecimal("152.54"))
                .grandTotal(new BigDecimal("1000.00"))
                .paymentStatus("PAID")
                .invoiceDate(order.getCreatedDate())
                .lines(List.of())
                .build();

        when(orderRepository.findById(430)).thenReturn(Optional.of(order));
        when(invoiceRepository.findByOrderId(430)).thenReturn(Optional.of(saved));

        InvoiceResponse first = invoiceService.getOrCreateInvoice(430, "cust-101", "CUSTOMER");
        InvoiceResponse second = invoiceService.getOrCreateInvoice(430, "cust-101", "CUSTOMER");

        assertThat(first.invoiceNumber()).isEqualTo("VDS-INV-2026-00430");
        assertThat(second.invoiceNumber()).isEqualTo(first.invoiceNumber());
        verify(invoiceRepository, never()).saveAndFlush(any());
    }

    @Test
    void pdfDownload_rendersValidPdfWithBrandingAndOmitsGstinWhenUnconfigured() {
        Invoice invoice = Invoice.builder()
                .id(88L)
                .invoiceNumber("VDS-INV-2026-00440")
                .orderId(440)
                .orderReference("ORD-261222-PDF")
                .customerId("cust-101")
                .customerName("Karthi")
                .customerEmail("karthi@example.com")
                .sellerName("V DigitaL SpacE")
                .sellerGstin(null)
                .supplyType("INTRA_STATE")
                .currency("INR")
                .subtotalAmount(new BigDecimal("1000.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxableAmount(new BigDecimal("847.46"))
                .gstRate(new BigDecimal("18.00"))
                .cgstAmount(new BigDecimal("76.27"))
                .sgstAmount(new BigDecimal("76.27"))
                .igstAmount(BigDecimal.ZERO)
                .totalTaxAmount(new BigDecimal("152.54"))
                .grandTotal(new BigDecimal("1000.00"))
                .paymentMethod("RAZORPAY")
                .paymentStatus("PAID")
                .taxInclusive(true)
                .invoiceDate(LocalDateTime.of(2026, 12, 22, 10, 0))
                .lines(List.of(InvoiceLine.builder()
                        .id(1L)
                        .productName("4K Monitor")
                        .sku("SKU-MON-4K")
                        .quantity(1)
                        .unitPrice(new BigDecimal("1000.00"))
                        .lineTotal(new BigDecimal("1000.00"))
                        .taxableAmount(new BigDecimal("847.46"))
                        .gstRate(new BigDecimal("18.00"))
                        .cgstAmount(new BigDecimal("76.27"))
                        .sgstAmount(new BigDecimal("76.27"))
                        .igstAmount(BigDecimal.ZERO)
                        .build()))
                .build();
        when(invoiceRepository.findById(88L)).thenReturn(Optional.of(invoice));

        ResponseEntity<byte[]> resp = invoiceController.downloadInvoicePdf(88L, "cust-101", "CUSTOMER");

        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(resp.getHeaders().getContentDisposition().getFilename()).isEqualTo("VDS-INV-2026-00440.pdf");
        String pdfText = new String(resp.getBody(), StandardCharsets.ISO_8859_1);
        assertThat(pdfText)
                .startsWith("%PDF-1.4")
                .contains("%%EOF")
                .contains("V DigitaL SpacE")
                .contains("VDS-INV-2026-00440")
                .contains("ORD-261222-PDF")
                .doesNotContain("GSTIN:");
    }

    @Test
    void pdfIncludesSellerGstinOnlyWhenConfigured() {
        billingProperties.setSellerGstin("33ABCDE1234F1Z5");
        Invoice invoice = Invoice.builder()
                .id(89L)
                .invoiceNumber("VDS-INV-2026-00441")
                .orderId(441)
                .orderReference("ORD-261222-GST")
                .customerId("cust-101")
                .sellerName("V DigitaL SpacE")
                .sellerGstin("33ABCDE1234F1Z5")
                .supplyType("INTER_STATE")
                .currency("INR")
                .subtotalAmount(new BigDecimal("1180.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxableAmount(new BigDecimal("1000.00"))
                .gstRate(new BigDecimal("18.00"))
                .cgstAmount(BigDecimal.ZERO)
                .sgstAmount(BigDecimal.ZERO)
                .igstAmount(new BigDecimal("180.00"))
                .totalTaxAmount(new BigDecimal("180.00"))
                .grandTotal(new BigDecimal("1180.00"))
                .paymentStatus("PAID")
                .invoiceDate(LocalDateTime.of(2026, 12, 22, 10, 0))
                .lines(List.of())
                .build();

        String pdfText = new String(pdfRenderer.renderInvoicePdf(invoice), StandardCharsets.ISO_8859_1);
        assertThat(pdfText).contains("GSTIN: 33ABCDE1234F1Z5").contains("IGST \\(18%\\)");
    }

    @Test
    void creditNote_generatedIdempotentlyForRefundedOrderAndBlockedForFailedRefund() {
        Order failed = sampleOrder(450, OrderStatus.CANCELLED, "REFUND_FAILED", null, null);
        when(orderRepository.findById(450)).thenReturn(Optional.of(failed));
        assertThatThrownBy(() -> invoiceService.getOrCreateCreditNote(450, "retry", "cust-101", "CUSTOMER"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getMsg())
                .asString()
                .contains("REFUNDED");

        Order pending = sampleOrder(451, OrderStatus.CANCELLED, "REFUND_PENDING", "rfnd_pending", new BigDecimal("500.00"));
        when(orderRepository.findById(451)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> invoiceService.getOrCreateCreditNote(451, "wait", "cust-101", "CUSTOMER"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getMsg())
                .asString()
                .contains("REFUNDED");

        Order refunded = sampleOrder(452, OrderStatus.CANCELLED, "REFUNDED", "rfnd_OK_452", new BigDecimal("500.00"));
        Invoice inv = Invoice.builder()
                .id(90L)
                .invoiceNumber("VDS-INV-2026-00452")
                .orderId(452)
                .orderReference(refunded.getReference())
                .customerId("cust-101")
                .sellerName("V DigitaL SpacE")
                .supplyType("INTRA_STATE")
                .currency("INR")
                .subtotalAmount(new BigDecimal("1000.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxableAmount(new BigDecimal("847.46"))
                .gstRate(new BigDecimal("18.00"))
                .cgstAmount(new BigDecimal("76.27"))
                .sgstAmount(new BigDecimal("76.27"))
                .igstAmount(BigDecimal.ZERO)
                .totalTaxAmount(new BigDecimal("152.54"))
                .grandTotal(new BigDecimal("1000.00"))
                .paymentStatus("REFUNDED")
                .invoiceDate(refunded.getCreatedDate())
                .lines(List.of())
                .build();

        AtomicReference<CreditNote> stored = new AtomicReference<>();
        AtomicLong seq = new AtomicLong(1);
        when(orderRepository.findById(452)).thenReturn(Optional.of(refunded));
        when(invoiceRepository.findByOrderId(452)).thenReturn(Optional.of(inv));
        when(invoiceRepository.findById(90L)).thenReturn(Optional.of(inv));
        when(creditNoteRepository.findByRefundReferenceId("rfnd_OK_452")).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(creditNoteRepository.saveAndFlush(any(CreditNote.class))).thenAnswer(i -> {
            CreditNote cn = i.getArgument(0);
            cn.setId(seq.getAndIncrement());
            stored.set(cn);
            return cn;
        });
        when(creditNoteRepository.findById(1L)).thenAnswer(i -> Optional.ofNullable(stored.get()));

        CreditNoteResponse first = invoiceService.getOrCreateCreditNote(452, "Customer cancelled", "cust-101", "CUSTOMER");
        CreditNoteResponse replay = invoiceService.getOrCreateCreditNote(452, "Duplicate click", "cust-101", "CUSTOMER");

        assertThat(first.creditNoteNumber()).isEqualTo("VDS-CN-2026-00452");
        assertThat(replay.creditNoteNumber()).isEqualTo(first.creditNoteNumber());
        assertThat(first.refundAmount()).isEqualByComparingTo("500.00");
        assertThat(first.taxableAdjustment().add(first.totalTaxAdjustment())).isEqualByComparingTo("500.00");
        assertThat(first.cgstAdjustment().add(first.sgstAdjustment())).isEqualByComparingTo(first.totalTaxAdjustment());
        assertThat(seq.get()).isEqualTo(2L); // Only saved once

        ResponseEntity<byte[]> pdfResp = invoiceController.downloadCreditNotePdf(1L, "cust-101", "CUSTOMER");
        String pdfText = new String(pdfResp.getBody(), StandardCharsets.ISO_8859_1);
        assertThat(pdfText).startsWith("%PDF-1.4").contains("CREDIT NOTE").contains("rfnd_OK_452").contains("VDS-INV-2026-00452");
    }

    @Test
    void authorization_enforcesOwnershipAndAdminRole() {
        Order order = sampleOrder(460, OrderStatus.CONFIRMED, "NONE", null, null);
        when(orderRepository.findById(460)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> invoiceService.getOrCreateInvoice(460, null, null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> invoiceService.getOrCreateInvoice(460, "cust-other", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> invoiceService.searchAdminInvoices(null, null, null, "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);

        when(invoiceRepository.findAllByOrderByInvoiceDateDesc()).thenReturn(List.of());
        assertThat(invoiceService.searchAdminInvoices(null, null, null, "ADMIN")).isEmpty();
    }
}
