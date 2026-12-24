package in.pandac.ecommerce.invoice;

import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.invoice.GstCalculator.LineTaxAllocation;
import in.pandac.ecommerce.invoice.InvoiceDtos.CreditNoteResponse;
import in.pandac.ecommerce.invoice.InvoiceDtos.GstBreakdown;
import in.pandac.ecommerce.invoice.InvoiceDtos.InvoiceLineResponse;
import in.pandac.ecommerce.invoice.InvoiceDtos.InvoiceResponse;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderMapper;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private static final Set<OrderStatus> SETTLED_STATUSES = EnumSet.of(
            OrderStatus.CONFIRMED,
            OrderStatus.PROCESSING,
            OrderStatus.SHIPPED,
            OrderStatus.DELIVERED
    );

    private final InvoiceRepository invoiceRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;
    private final DownstreamOrderGateway downstreamGateway;
    private final BillingProperties billingProperties;
    private final InvoicePdfRenderer pdfRenderer;
    private final PlatformTransactionManager transactionManager;

    public InvoiceResponse getOrCreateInvoice(Integer orderId, String requesterId, String requesterRole) {
        requireUser(requesterId, requesterRole);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with ID: " + orderId));
        enforceOwnership(order.getCustomerId(), requesterId, requesterRole);
        ensureInvoiceEligible(order);

        Invoice invoice = findOrCreateInvoiceEntity(order);
        return toInvoiceResponse(invoice, creditNoteRepository.findAllByInvoiceIdOrderByIssuedDateDesc(invoice.getId()));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceByOrderId(Integer orderId, String requesterId, String requesterRole) {
        requireUser(requesterId, requesterRole);
        Invoice invoice = invoiceRepository.findByOrderId(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No invoice has been generated yet for order ID: " + orderId));
        enforceOwnership(invoice.getCustomerId(), requesterId, requesterRole);
        return toInvoiceResponse(invoice, creditNoteRepository.findAllByInvoiceIdOrderByIssuedDateDesc(invoice.getId()));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceById(Long invoiceId, String requesterId, String requesterRole) {
        requireUser(requesterId, requesterRole);
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new EntityNotFoundException("No invoice found with ID: " + invoiceId));
        enforceOwnership(invoice.getCustomerId(), requesterId, requesterRole);
        return toInvoiceResponse(invoice, creditNoteRepository.findAllByInvoiceIdOrderByIssuedDateDesc(invoice.getId()));
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> getMyInvoices(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authentication required to view invoices.");
        }
        List<Invoice> invoices = invoiceRepository.findAllByCustomerIdOrderByInvoiceDateDesc(requesterId.trim());
        return hydrateInvoices(invoices);
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> searchAdminInvoices(
            Integer orderId,
            String invoiceNumber,
            String customerId,
            String requesterRole
    ) {
        requireAdmin(requesterRole);
        List<Invoice> matches;
        if (orderId != null) {
            matches = invoiceRepository.findByOrderId(orderId).map(List::of).orElse(List.of());
        } else if (invoiceNumber != null && !invoiceNumber.isBlank()) {
            String trimmed = invoiceNumber.trim();
            Optional<Invoice> exact = invoiceRepository.findByInvoiceNumberIgnoreCase(trimmed);
            if (exact.isPresent()) {
                matches = List.of(exact.get());
            } else {
                String lower = trimmed.toLowerCase();
                matches = invoiceRepository.findAllByOrderByInvoiceDateDesc().stream()
                        .filter(inv -> inv.getInvoiceNumber() != null && inv.getInvoiceNumber().toLowerCase().contains(lower))
                        .toList();
            }
        } else if (customerId != null && !customerId.isBlank()) {
            matches = invoiceRepository.findAllByCustomerIdOrderByInvoiceDateDesc(customerId.trim());
        } else {
            matches = invoiceRepository.findAllByOrderByInvoiceDateDesc();
        }
        return hydrateInvoices(matches);
    }

    public CreditNoteResponse getOrCreateCreditNote(
            Integer orderId,
            String reason,
            String requesterId,
            String requesterRole
    ) {
        requireUser(requesterId, requesterRole);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with ID: " + orderId));
        enforceOwnership(order.getCustomerId(), requesterId, requesterRole);

        String refundStatus = order.getRefundStatus() != null ? order.getRefundStatus().trim().toUpperCase() : "NONE";
        if (!"REFUNDED".equals(refundStatus)) {
            throw new BusinessException(
                    "Credit note cannot be generated until refund is confirmed as REFUNDED (current status: "
                            + refundStatus + ")."
            );
        }
        if (order.getRefundId() == null || order.getRefundId().isBlank()) {
            throw new BusinessException("Credit note requires a verified refund reference ID.");
        }

        String refundRef = order.getRefundId().trim();
        Optional<CreditNote> existing = creditNoteRepository.findByRefundReferenceId(refundRef);
        if (existing.isPresent()) {
            return toCreditNoteResponse(existing.get());
        }

        Invoice invoice = findOrCreateInvoiceEntity(order);
        CreditNote created = createCreditNoteWithIdempotency(order, invoice, refundRef, reason);
        return toCreditNoteResponse(created);
    }

    @Transactional(readOnly = true)
    public PdfDownload getInvoicePdf(Long invoiceId, String requesterId, String requesterRole) {
        requireUser(requesterId, requesterRole);
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new EntityNotFoundException("No invoice found with ID: " + invoiceId));
        enforceOwnership(invoice.getCustomerId(), requesterId, requesterRole);
        byte[] bytes = pdfRenderer.renderInvoicePdf(invoice);
        return new PdfDownload(invoice.getInvoiceNumber() + ".pdf", bytes);
    }

    @Transactional(readOnly = true)
    public PdfDownload getCreditNotePdf(Long creditNoteId, String requesterId, String requesterRole) {
        requireUser(requesterId, requesterRole);
        CreditNote cn = creditNoteRepository.findById(creditNoteId)
                .orElseThrow(() -> new EntityNotFoundException("No credit note found with ID: " + creditNoteId));
        enforceOwnership(cn.getCustomerId(), requesterId, requesterRole);
        Invoice invoice = invoiceRepository.findById(cn.getInvoiceId())
                .orElseThrow(() -> new EntityNotFoundException("Original invoice not found for credit note ID: " + creditNoteId));
        byte[] bytes = pdfRenderer.renderCreditNotePdf(cn, invoice);
        return new PdfDownload(cn.getCreditNoteNumber() + ".pdf", bytes);
    }

    private Invoice findOrCreateInvoiceEntity(Order order) {
        Optional<Invoice> existing = invoiceRepository.findByOrderId(order.getId());
        if (existing.isPresent()) {
            return existing.get();
        }

        // Perform downstream enrichment outside the DB write transaction
        CustomerResponse customer = fetchCustomerSafely(order.getCustomerId());
        List<OrderLine> orderLines = orderLineRepository.findAllByOrderId(order.getId());
        Map<Integer, String> skuByProductId = new LinkedHashMap<>();
        for (OrderLine ol : orderLines) {
            if (ol.getProductId() != null && !skuByProductId.containsKey(ol.getProductId())) {
                ProductCatalogResponse product = fetchProductSafely(ol.getProductId());
                if (product != null && product.sku() != null && !product.sku().isBlank()) {
                    skuByProductId.put(ol.getProductId(), product.sku().trim());
                }
            }
        }

        try {
            return runInWriteTx(() -> {
                Optional<Invoice> recheck = invoiceRepository.findByOrderId(order.getId());
                if (recheck.isPresent()) {
                    return recheck.get();
                }
                Invoice built = buildInvoiceEntity(order, orderLines, customer, skuByProductId);
                return invoiceRepository.saveAndFlush(built);
            });
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent invoice creation detected for orderId={}; returning existing invoice", order.getId());
            return invoiceRepository.findByOrderId(order.getId())
                    .orElseThrow(() -> ex);
        }
    }

    private CreditNote createCreditNoteWithIdempotency(Order order, Invoice invoice, String refundRef, String customReason) {
        try {
            return runInWriteTx(() -> {
                Optional<CreditNote> recheck = creditNoteRepository.findByRefundReferenceId(refundRef);
                if (recheck.isPresent()) {
                    return recheck.get();
                }
                GstBreakdown breakdown = GstCalculator.calculateCreditNote(invoice, order.getRefundAmount());
                LocalDateTime issuedDate = order.getRefundedAt() != null ? order.getRefundedAt() : LocalDateTime.now();
                String creditNoteNo = buildCreditNoteNumber(order, refundRef, issuedDate.getYear());
                String safeReason = (customReason != null && !customReason.isBlank())
                        ? customReason.trim()
                        : (order.getFailureReason() != null && !order.getFailureReason().isBlank()
                                ? order.getFailureReason().trim()
                                : "Order cancelled and refunded");
                if (safeReason.length() > 500) {
                    safeReason = safeReason.substring(0, 500);
                }

                CreditNote cn = CreditNote.builder()
                        .creditNoteNumber(creditNoteNo)
                        .invoiceId(invoice.getId())
                        .invoiceNumber(invoice.getInvoiceNumber())
                        .orderId(order.getId())
                        .orderReference(order.getReference())
                        .customerId(order.getCustomerId())
                        .refundReferenceId(refundRef)
                        .refundAmount(breakdown.grandTotal())
                        .taxableAdjustment(breakdown.taxableAmount())
                        .gstRate(breakdown.gstRate())
                        .cgstAdjustment(breakdown.cgstAmount())
                        .sgstAdjustment(breakdown.sgstAmount())
                        .igstAdjustment(breakdown.igstAmount())
                        .totalTaxAdjustment(breakdown.totalTaxAmount())
                        .supplyType(breakdown.supplyType())
                        .currency(invoice.getCurrency())
                        .reason(safeReason)
                        .issuedDate(issuedDate)
                        .createdDate(LocalDateTime.now())
                        .build();
                return creditNoteRepository.saveAndFlush(cn);
            });
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent credit note creation detected for refundRef={}; returning existing record", refundRef);
            return creditNoteRepository.findByRefundReferenceId(refundRef)
                    .orElseThrow(() -> ex);
        }
    }

    private Invoice buildInvoiceEntity(
            Order order,
            List<OrderLine> orderLines,
            CustomerResponse customer,
            Map<Integer, String> skuByProductId
    ) {
        LocalDateTime invoiceDate = order.getCreatedDate() != null ? order.getCreatedDate() : LocalDateTime.now();
        String invoiceNumber = String.format("VDS-INV-%d-%05d", invoiceDate.getYear(), order.getId());

        BigDecimal subtotal = order.getSubtotalAmount() != null
                ? GstCalculator.scale2(order.getSubtotalAmount())
                : orderLines.stream()
                        .map(ol -> ol.getLineTotal() != null
                                ? ol.getLineTotal()
                                : safe(ol.getUnitPrice()).multiply(BigDecimal.valueOf(ol.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        subtotal = GstCalculator.scale2(subtotal);

        BigDecimal discount = GstCalculator.scale2(order.getDiscountAmount());
        BigDecimal payableTotal = order.getTotalAmount() != null
                ? GstCalculator.scale2(order.getTotalAmount())
                : subtotal.subtract(discount).max(BigDecimal.ZERO);

        boolean taxInclusive = billingProperties.isTaxInclusive();
        BigDecimal gstRate = billingProperties.safeGstRate();
        String supplyType = GstCalculator.normalizeSupplyType(billingProperties.getDefaultSupplyType());

        GstBreakdown header = GstCalculator.calculate(payableTotal, gstRate, taxInclusive, supplyType);

        String customerName = formatCustomerName(customer);
        String customerEmail = (customer != null && customer.email() != null && !customer.email().isBlank())
                ? customer.email().trim()
                : null;
        String billingAddress = formatBillingAddress(order, customer);
        String paymentStatus = OrderMapper.derivePaymentStatus(order.getStatus(), order.getRefundStatus());

        Invoice invoice = Invoice.builder()
                .invoiceNumber(invoiceNumber)
                .orderId(order.getId())
                .orderReference(order.getReference())
                .customerId(order.getCustomerId())
                .customerName(customerName)
                .customerEmail(customerEmail)
                .billingAddress(billingAddress)
                .sellerName(billingProperties.normalizedSellerName())
                .sellerGstin(billingProperties.normalizedGstin())
                .sellerAddress(billingProperties.normalizedAddress())
                .sellerState(billingProperties.normalizedState())
                .sellerStateCode(billingProperties.normalizedStateCode())
                .sellerEmail(billingProperties.normalizedEmail())
                .placeOfSupply(GstCalculator.resolvePlaceOfSupply(billingProperties))
                .supplyType(header.supplyType())
                .currency(billingProperties.getCurrency() != null && !billingProperties.getCurrency().isBlank()
                        ? billingProperties.getCurrency().trim().toUpperCase()
                        : "INR")
                .subtotalAmount(subtotal)
                .discountAmount(discount)
                .taxableAmount(header.taxableAmount())
                .gstRate(header.gstRate())
                .cgstAmount(header.cgstAmount())
                .sgstAmount(header.sgstAmount())
                .igstAmount(header.igstAmount())
                .totalTaxAmount(header.totalTaxAmount())
                .grandTotal(header.grandTotal())
                .couponCode(order.getCouponCode())
                .paymentMethod(order.getPaymentMethod() != null ? order.getPaymentMethod().name() : null)
                .paymentStatus(paymentStatus)
                .taxInclusive(taxInclusive)
                .invoiceDate(invoiceDate)
                .createdDate(LocalDateTime.now())
                .lines(new ArrayList<>())
                .build();

        List<BigDecimal> rawLineTotals = orderLines.stream()
                .map(ol -> ol.getLineTotal() != null
                        ? GstCalculator.scale2(ol.getLineTotal())
                        : GstCalculator.scale2(safe(ol.getUnitPrice()).multiply(BigDecimal.valueOf(ol.getQuantity()))))
                .toList();
        List<LineTaxAllocation> allocations = GstCalculator.allocateLines(rawLineTotals, header);

        for (int i = 0; i < orderLines.size(); i++) {
            OrderLine ol = orderLines.get(i);
            LineTaxAllocation alloc = allocations.get(i);
            String productName = (ol.getProductName() != null && !ol.getProductName().isBlank())
                    ? ol.getProductName().trim()
                    : "Product #" + ol.getProductId();
            InvoiceLine invLine = InvoiceLine.builder()
                    .invoice(invoice)
                    .productId(ol.getProductId())
                    .productName(productName)
                    .sku(ol.getProductId() != null ? skuByProductId.get(ol.getProductId()) : null)
                    .hsnCode(null)
                    .quantity(ol.getQuantity())
                    .unitPrice(GstCalculator.scale2(ol.getUnitPrice()))
                    .lineTotal(rawLineTotals.get(i))
                    .taxableAmount(alloc.taxableAmount())
                    .gstRate(header.gstRate())
                    .cgstAmount(alloc.cgstAmount())
                    .sgstAmount(alloc.sgstAmount())
                    .igstAmount(alloc.igstAmount())
                    .build();
            invoice.getLines().add(invLine);
        }

        return invoice;
    }

    private String buildCreditNoteNumber(Order order, String refundRef, int year) {
        String base = String.format("VDS-CN-%d-%05d", year, order.getId());
        if (creditNoteRepository.findAllByOrderIdOrderByIssuedDateDesc(order.getId()).isEmpty()) {
            return base;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(refundRef.getBytes(StandardCharsets.UTF_8));
            String suffix = String.format("%02X%02X", digest[0], digest[1]);
            return base + "-" + suffix;
        } catch (Exception ex) {
            return base + "-R";
        }
    }

    private void ensureInvoiceEligible(Order order) {
        OrderStatus status = order.getStatus();
        if (order.getPaymentMethod() == in.pandac.ecommerce.order.PaymentMethod.COD
                && order.getCodCollectedAt() == null) {
            throw new BusinessException(
                    "Invoice can only be generated for Cash on Delivery orders after cash collection is recorded.");
        }
        if (status != null && SETTLED_STATUSES.contains(status)) {
            return;
        }
        boolean cancelledWithRefund = status == OrderStatus.CANCELLED
                && "REFUNDED".equalsIgnoreCase(order.getRefundStatus())
                && order.getRefundId() != null
                && !order.getRefundId().isBlank();
        if (cancelledWithRefund) {
            return;
        }
        throw new BusinessException(
                "Invoice can only be generated for paid orders (current order status: "
                        + (status != null ? status.name() : "UNKNOWN")
                        + ", refund status: "
                        + (order.getRefundStatus() != null ? order.getRefundStatus() : "NONE")
                        + ")."
        );
    }

    public PdfDownload getOrCreateInvoicePdfForOrderInternal(Integer orderId) {
        InvoiceResponse inv = getOrCreateInvoice(orderId, null, "ADMIN");
        return getInvoicePdf(inv.id(), null, "ADMIN");
    }

    public Optional<PdfDownload> findOrCreateCreditNotePdfForOrderInternal(Integer orderId) {
        List<CreditNote> existing = creditNoteRepository.findAllByOrderIdOrderByIssuedDateDesc(orderId);
        if (!existing.isEmpty()) {
            return Optional.of(getCreditNotePdf(existing.get(0).getId(), null, "ADMIN"));
        }
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order != null && "REFUNDED".equalsIgnoreCase(order.getRefundStatus())
                && order.getRefundId() != null && !order.getRefundId().isBlank()) {
            CreditNoteResponse cn = getOrCreateCreditNote(orderId, "Order refund", null, "ADMIN");
            return Optional.of(getCreditNotePdf(cn.id(), null, "ADMIN"));
        }
        return Optional.empty();
    }

    private List<InvoiceResponse> hydrateInvoices(List<Invoice> invoices) {
        if (invoices == null || invoices.isEmpty()) {
            return List.of();
        }
        List<Long> invoiceIds = invoices.stream().map(Invoice::getId).toList();
        Map<Long, List<CreditNote>> creditNotesByInvoice = creditNoteRepository
                .findAllByInvoiceIdInOrderByIssuedDateDesc(invoiceIds)
                .stream()
                .collect(Collectors.groupingBy(CreditNote::getInvoiceId));
        return invoices.stream()
                .map(inv -> toInvoiceResponse(inv, creditNotesByInvoice.getOrDefault(inv.getId(), Collections.emptyList())))
                .toList();
    }

    private InvoiceResponse toInvoiceResponse(Invoice inv, List<CreditNote> creditNotes) {
        List<InvoiceLineResponse> lineResponses = (inv.getLines() != null ? inv.getLines() : List.<InvoiceLine>of())
                .stream()
                .map(l -> new InvoiceLineResponse(
                        l.getId(),
                        l.getProductId(),
                        l.getProductName(),
                        l.getSku(),
                        l.getHsnCode(),
                        l.getQuantity(),
                        l.getUnitPrice(),
                        l.getLineTotal(),
                        l.getTaxableAmount(),
                        l.getGstRate(),
                        l.getCgstAmount(),
                        l.getSgstAmount(),
                        l.getIgstAmount()
                ))
                .toList();
        List<CreditNoteResponse> cnResponses = (creditNotes != null ? creditNotes : List.<CreditNote>of())
                .stream()
                .map(this::toCreditNoteResponse)
                .toList();
        return new InvoiceResponse(
                inv.getId(),
                inv.getInvoiceNumber(),
                inv.getOrderId(),
                inv.getOrderReference(),
                inv.getCustomerId(),
                inv.getCustomerName(),
                inv.getCustomerEmail(),
                inv.getBillingAddress(),
                inv.getSellerName(),
                inv.getSellerGstin(),
                inv.getSellerAddress(),
                inv.getSellerState(),
                inv.getSellerStateCode(),
                inv.getSellerEmail(),
                inv.getPlaceOfSupply(),
                inv.getSupplyType(),
                inv.getCurrency(),
                inv.getSubtotalAmount(),
                inv.getDiscountAmount(),
                inv.getTaxableAmount(),
                inv.getGstRate(),
                inv.getCgstAmount(),
                inv.getSgstAmount(),
                inv.getIgstAmount(),
                inv.getTotalTaxAmount(),
                inv.getGrandTotal(),
                inv.getCouponCode(),
                inv.getPaymentMethod(),
                inv.getPaymentStatus(),
                inv.isTaxInclusive(),
                inv.getInvoiceDate(),
                lineResponses,
                cnResponses
        );
    }

    private CreditNoteResponse toCreditNoteResponse(CreditNote cn) {
        return new CreditNoteResponse(
                cn.getId(),
                cn.getCreditNoteNumber(),
                cn.getInvoiceId(),
                cn.getInvoiceNumber(),
                cn.getOrderId(),
                cn.getOrderReference(),
                cn.getCustomerId(),
                cn.getRefundReferenceId(),
                cn.getRefundAmount(),
                cn.getTaxableAdjustment(),
                cn.getGstRate(),
                cn.getCgstAdjustment(),
                cn.getSgstAdjustment(),
                cn.getIgstAdjustment(),
                cn.getTotalTaxAdjustment(),
                cn.getSupplyType(),
                cn.getCurrency(),
                cn.getReason(),
                cn.getIssuedDate()
        );
    }

    private <T> T runInWriteTx(java.util.function.Supplier<T> action) {
        if (transactionManager == null) {
            return action.get();
        }
        TransactionTemplate tt = new TransactionTemplate(transactionManager);
        return tt.execute(status -> action.get());
    }

    private CustomerResponse fetchCustomerSafely(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return null;
        }
        try {
            return downstreamGateway.findCustomerById(customerId);
        } catch (Exception ex) {
            log.warn("Invoice enrichment skipped customer lookup customerId={}: {}", customerId, ex.getMessage());
            return null;
        }
    }

    private ProductCatalogResponse fetchProductSafely(Integer productId) {
        try {
            return downstreamGateway.findProductById(productId);
        } catch (Exception ex) {
            log.warn("Invoice enrichment skipped product SKU lookup productId={}: {}", productId, ex.getMessage());
            return null;
        }
    }

    private String formatCustomerName(CustomerResponse customer) {
        if (customer == null) {
            return null;
        }
        String first = customer.firstname() != null ? customer.firstname().trim() : "";
        String last = customer.lastname() != null ? customer.lastname().trim() : "";
        String full = (first + " " + last).trim();
        return full.isEmpty() ? null : full;
    }

    private String formatBillingAddress(Order order, CustomerResponse customer) {
        String fullName = order.getShippingFullName();
        String street = order.getShippingStreet();
        String house = order.getShippingHouseNumber();
        String city = order.getShippingCity();
        String state = order.getShippingState();
        String zip = order.getShippingZipCode();
        if ((street == null || street.isBlank()) && customer != null && customer.address() != null) {
            street = customer.address().street();
            house = customer.address().houseNumber();
            zip = customer.address().zipCode();
        }
        List<String> parts = new ArrayList<>();
        if (fullName != null && !fullName.isBlank()) parts.add(fullName.trim());
        if (house != null && !house.isBlank()) parts.add(house.trim());
        if (street != null && !street.isBlank()) parts.add(street.trim());
        if (city != null && !city.isBlank()) parts.add(city.trim());
        if (state != null && !state.isBlank()) parts.add(state.trim());
        if (zip != null && !zip.isBlank()) parts.add(zip.trim());
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private BigDecimal safe(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private void requireUser(String requesterId, String requesterRole) {
        boolean hasId = requesterId != null && !requesterId.isBlank();
        boolean isAdmin = "ADMIN".equalsIgnoreCase(requesterRole);
        if (!hasId && !isAdmin) {
            throw new UnauthorizedException("Authentication required to access invoices.");
        }
    }

    private void enforceOwnership(String ownerCustomerId, String requesterId, String requesterRole) {
        if ("ADMIN".equalsIgnoreCase(requesterRole)) {
            return;
        }
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authentication required to access invoices.");
        }
        if (ownerCustomerId == null || !ownerCustomerId.equals(requesterId.trim())) {
            throw new ForbiddenException("You are not allowed to access another customer's invoice.");
        }
    }

    private void requireAdmin(String requesterRole) {
        if (!"ADMIN".equalsIgnoreCase(requesterRole)) {
            throw new ForbiddenException("Administrator privileges are required to access all invoices.");
        }
    }

    public record PdfDownload(String filename, byte[] content) {}
}
