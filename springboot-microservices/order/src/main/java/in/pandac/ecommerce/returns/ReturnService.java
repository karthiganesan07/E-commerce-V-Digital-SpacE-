package in.pandac.ecommerce.returns;

import in.pandac.ecommerce.admin.AdminAuditPublisher;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.invoice.InvoiceDtos.CreditNoteResponse;
import in.pandac.ecommerce.invoice.InvoiceService;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import in.pandac.ecommerce.product.PurchaseRequest;
import in.pandac.ecommerce.returns.ReturnDtos.AdminDecisionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.CreateReturnRequest;
import in.pandac.ecommerce.returns.ReturnDtos.QcInspectionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.ReturnHistoryEntry;
import in.pandac.ecommerce.returns.ReturnDtos.ReturnResponse;
import in.pandac.ecommerce.returns.ReturnDtos.SchedulePickupRequest;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class ReturnService {

    private final ReturnRequestRepository returnRepository;
    private final ReturnStatusHistoryRepository historyRepository;
    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;
    private final DownstreamOrderGateway downstreamGateway;
    private final InvoiceService invoiceService;
    private final AdminAuditPublisher auditPublisher;
    private final int returnWindowDays;
    private final boolean restockOnQcPass;

    public ReturnService(
            ReturnRequestRepository returnRepository,
            ReturnStatusHistoryRepository historyRepository,
            OrderRepository orderRepository,
            OrderLineRepository orderLineRepository,
            DownstreamOrderGateway downstreamGateway,
            InvoiceService invoiceService
    ) {
        this(returnRepository, historyRepository, orderRepository, orderLineRepository,
                downstreamGateway, invoiceService, null, 14, true);
    }

    @Autowired
    public ReturnService(
            ReturnRequestRepository returnRepository,
            ReturnStatusHistoryRepository historyRepository,
            OrderRepository orderRepository,
            OrderLineRepository orderLineRepository,
            DownstreamOrderGateway downstreamGateway,
            InvoiceService invoiceService,
            @Autowired(required = false) AdminAuditPublisher auditPublisher,
            @Value("${app.returns.window-days:14}") int returnWindowDays,
            @Value("${app.returns.restock-on-qc-pass:true}") boolean restockOnQcPass
    ) {
        this.returnRepository = returnRepository;
        this.historyRepository = historyRepository;
        this.orderRepository = orderRepository;
        this.orderLineRepository = orderLineRepository;
        this.downstreamGateway = downstreamGateway;
        this.invoiceService = invoiceService;
        this.auditPublisher = auditPublisher;
        this.returnWindowDays = returnWindowDays > 0 ? returnWindowDays : 14;
        this.restockOnQcPass = restockOnQcPass;
    }

    @Transactional
    public ReturnResponse createReturn(
            CreateReturnRequest request,
            String headerIdempotencyKey,
            String requesterId,
            String requesterRole
    ) {
        String userId = requireUser(requesterId);
        String idemKey = firstNonBlank(headerIdempotencyKey, request.idempotencyKey());
        if (idemKey != null) {
            Optional<ReturnRequest> existing = returnRepository.findByIdempotencyKey(idemKey);
            if (existing.isPresent()) {
                enforceOwnership(existing.get().getCustomerId(), userId, requesterRole);
                return toResponse(existing.get());
            }
        }

        Order order = orderRepository.findById(request.orderId())
                .orElseThrow(() -> new EntityNotFoundException("Order not found with ID: " + request.orderId()));
        enforceOwnership(order.getCustomerId(), userId, requesterRole);

        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessException("Returns can only be requested for delivered orders (current status: "
                    + order.getStatus() + ").");
        }
        LocalDateTime referenceDate = order.getLastModifiedDate() != null
                ? order.getLastModifiedDate()
                : order.getCreatedDate();
        if (referenceDate != null) {
            long daysSinceDelivery = Duration.between(referenceDate, LocalDateTime.now()).toDays();
            if (daysSinceDelivery > returnWindowDays) {
                throw new BusinessException("Return window of " + returnWindowDays + " days has expired for order #" + order.getId() + ".");
            }
        }

        List<OrderLine> orderLines = orderLineRepository.findAllByOrderId(order.getId());
        OrderLine line = orderLines.stream()
                .filter(l -> l.getId().equals(request.orderLineId()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException(
                        "Order item #" + request.orderLineId() + " does not belong to order #" + order.getId()));

        double alreadyRequested = returnRepository.findAllByOrderIdAndOrderLineId(order.getId(), line.getId()).stream()
                .filter(r -> r.getStatus() != ReturnStatus.REJECTED)
                .mapToDouble(ReturnRequest::getQuantity)
                .sum();
        if (alreadyRequested + request.quantity() > line.getQuantity() + 0.0001) {
            throw new BusinessException("Requested return quantity (" + request.quantity()
                    + ") exceeds remaining returnable units ("
                    + Math.max(0, line.getQuantity() - alreadyRequested) + ").");
        }

        BigDecimal unitAmount = computeEffectiveLineUnitPrice(line);
        BigDecimal refundAmount = unitAmount
                .multiply(BigDecimal.valueOf(request.quantity()))
                .setScale(2, RoundingMode.HALF_UP);

        String customerEmail = null;
        try {
            CustomerResponse cust = downstreamGateway.findCustomerById(order.getCustomerId());
            if (cust != null) customerEmail = cust.email();
        } catch (Exception ignored) {
        }

        String rmaNumber = "RMA-" + LocalDateTime.now().getYear() + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();

        ReturnRequest entity = ReturnRequest.builder()
                .rmaNumber(rmaNumber)
                .orderId(order.getId())
                .orderReference(order.getReference())
                .orderLineId(line.getId())
                .productId(line.getProductId())
                .productName(line.getProductName())
                .customerId(order.getCustomerId())
                .customerEmail(customerEmail)
                .quantity(request.quantity())
                .refundAmount(refundAmount)
                .resolutionType(request.resolutionType())
                .reasonCode(request.reasonCode())
                .reasonDetails(request.reasonDetails())
                .evidenceUrl(request.evidenceUrl())
                .status(ReturnStatus.REQUESTED)
                .qcResult(ReturnQcResult.PENDING)
                .idempotencyKey(idemKey)
                .build();

        ReturnRequest saved = returnRepository.save(entity);
        recordHistory(saved.getId(), null, ReturnStatus.REQUESTED, userId, requesterRole,
                "Customer submitted " + request.resolutionType().name() + " request: " + request.reasonCode().name());
        return toResponse(saved);
    }

    public List<ReturnResponse> findMyReturns(String requesterId) {
        String userId = requireUser(requesterId);
        return returnRepository.findAllByCustomerIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    public ReturnResponse findById(Long id, String requesterId, String requesterRole) {
        ReturnRequest req = getEntity(id);
        enforceOwnership(req.getCustomerId(), requesterId, requesterRole);
        return toResponse(req);
    }

    public List<ReturnResponse> findAllAdmin(ReturnStatus statusFilter, String requesterRole) {
        requireAdmin(requesterRole);
        List<ReturnRequest> list = statusFilter != null
                ? returnRepository.findAllByStatusOrderByCreatedAtDesc(statusFilter)
                : returnRepository.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional
    public ReturnResponse approve(Long id, AdminDecisionRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.APPROVED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.REQUESTED);
        ReturnStatus prev = req.getStatus();
        req.setStatus(ReturnStatus.APPROVED);
        req.setReviewedBy(adminId);
        req.setReviewedAt(LocalDateTime.now());
        if (body != null && body.adminNotes() != null) {
            req.setAdminNotes(body.adminNotes());
        }
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.APPROVED, adminId, "ADMIN",
                body != null ? body.adminNotes() : "Approved for reverse pickup");
        audit("RETURN_APPROVED", saved, prev.name(), "APPROVED", adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse reject(Long id, AdminDecisionRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.REJECTED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.REQUESTED, ReturnStatus.APPROVED, ReturnStatus.QC_FAILED);
        String reason = body != null && body.adminNotes() != null && !body.adminNotes().isBlank()
                ? body.adminNotes().trim()
                : "Return request did not meet eligibility criteria";
        ReturnStatus prev = req.getStatus();
        req.setStatus(ReturnStatus.REJECTED);
        req.setReviewedBy(adminId);
        req.setReviewedAt(LocalDateTime.now());
        req.setAdminNotes(reason);
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.REJECTED, adminId, "ADMIN", reason);
        audit("RETURN_REJECTED", saved, prev.name(), "REJECTED", adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse schedulePickup(Long id, SchedulePickupRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.PICKUP_SCHEDULED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.APPROVED);
        ReturnStatus prev = req.getStatus();
        String carrier = body != null && body.carrier() != null && !body.carrier().isBlank()
                ? body.carrier().trim()
                : "VDS Express Reverse Logistics";
        LocalDateTime when = body != null && body.scheduledAt() != null
                ? body.scheduledAt()
                : LocalDateTime.now().plusDays(1);
        req.setStatus(ReturnStatus.PICKUP_SCHEDULED);
        req.setPickupCarrier(carrier);
        req.setPickupScheduledAt(when);
        req.setPickupLabel("LBL-" + req.getRmaNumber() + "-REV");
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.PICKUP_SCHEDULED, adminId, "ADMIN",
                "Pickup scheduled via " + carrier + " (" + saved.getPickupLabel() + ")");
        audit("RETURN_PICKUP_SCHEDULED", saved, prev.name(), "PICKUP_SCHEDULED", adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse markItemReceived(Long id, AdminDecisionRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.ITEM_RECEIVED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.APPROVED, ReturnStatus.PICKUP_SCHEDULED);
        ReturnStatus prev = req.getStatus();
        req.setStatus(ReturnStatus.ITEM_RECEIVED);
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.ITEM_RECEIVED, adminId, "ADMIN",
                body != null && body.adminNotes() != null ? body.adminNotes() : "Returned item received at warehouse");
        audit("RETURN_ITEM_RECEIVED", saved, prev.name(), "ITEM_RECEIVED", adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse inspectQc(Long id, QcInspectionRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        requireState(req, ReturnStatus.ITEM_RECEIVED);
        ReturnStatus prev = req.getStatus();
        boolean passed = Boolean.TRUE.equals(body.passed());
        req.setQcResult(passed ? ReturnQcResult.PASSED : ReturnQcResult.FAILED);
        req.setQcNotes(body.qcNotes());
        req.setStatus(passed ? ReturnStatus.QC_PASSED : ReturnStatus.QC_FAILED);

        if (passed && restockOnQcPass && !req.isStockRestored()) {
            downstreamGateway.restoreStock(
                    "RMA-" + req.getRmaNumber(),
                    List.of(new PurchaseRequest(req.getProductId(), req.getQuantity()))
            );
            req.setStockRestored(true);
        }

        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), saved.getStatus(), adminId, "ADMIN",
                (passed ? "QC Passed: " : "QC Failed: ") + (body.qcNotes() != null ? body.qcNotes() : ""));
        audit("RETURN_QC_" + (passed ? "PASSED" : "FAILED"), saved, prev.name(), saved.getStatus().name(), adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse completeRefund(Long id, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.REFUNDED || req.getStatus() == ReturnStatus.COMPLETED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.QC_PASSED, ReturnStatus.REFUND_INITIATED);
        if (req.getResolutionType() != ReturnResolution.REFUND) {
            throw new BusinessException("Refund completion is only valid for REFUND return requests.");
        }

        Order order = orderRepository.findById(req.getOrderId())
                .orElseThrow(() -> new EntityNotFoundException("Order not found with ID: " + req.getOrderId()));

        if (order.getPaymentMethod() == PaymentMethod.COD && order.getCodCollectedAt() == null) {
            throw new BusinessException("Cannot issue refund on an uncollected Cash on Delivery order.");
        }
        if (order.getPaymentId() == null) {
            throw new BusinessException("Order #" + order.getId() + " has no payment record to refund.");
        }

        ReturnStatus prev = req.getStatus();
        PaymentGatewayResponse paymentRes = downstreamGateway.refundPayment(
                order.getPaymentId(),
                "Return " + req.getRmaNumber() + ": " + req.getReasonCode().name(),
                adminId,
                "ADMIN"
        );
        String pStatus = paymentRes.status() != null ? paymentRes.status().toUpperCase() : "";
        if (!"REFUNDED".equals(pStatus)) {
            req.setStatus(ReturnStatus.REFUND_INITIATED);
            req.setRefundReferenceId(paymentRes.refundId());
            ReturnRequest savedPending = returnRepository.save(req);
            recordHistory(savedPending.getId(), prev.name(), ReturnStatus.REFUND_INITIATED, adminId, "ADMIN",
                    "Refund initiated via payment gateway (status: " + pStatus + ")");
            return toResponse(savedPending);
        }

        String refundRef = paymentRes.refundId() != null ? paymentRes.refundId() : "RF-RMA-" + req.getRmaNumber();
        req.setRefundReferenceId(refundRef);
        try {
            CreditNoteResponse cn = invoiceService.getOrCreateCreditNote(
                    order.getId(),
                    "Return " + req.getRmaNumber() + " (" + req.getReasonCode().name() + ")",
                    adminId,
                    "ADMIN"
            );
            req.setCreditNoteNumber(cn.creditNoteNumber());
        } catch (Exception ex) {
            log.warn("Credit note generation skipped for return rma={}: {}", req.getRmaNumber(), ex.getMessage());
        }
        req.setStatus(ReturnStatus.COMPLETED);
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.COMPLETED, adminId, "ADMIN",
                "Refund completed (" + refundRef + ")"
                        + (saved.getCreditNoteNumber() != null ? ", Credit Note " + saved.getCreditNoteNumber() : ""));
        audit("RETURN_REFUND_COMPLETED", saved, prev.name(), "COMPLETED", adminId);
        return toResponse(saved);
    }

    @Transactional
    public ReturnResponse completeReplacement(Long id, AdminDecisionRequest body, String adminId, String requesterRole) {
        requireAdmin(requesterRole);
        ReturnRequest req = getEntity(id);
        if (req.getStatus() == ReturnStatus.REPLACEMENT_SHIPPED || req.getStatus() == ReturnStatus.COMPLETED) {
            return toResponse(req);
        }
        requireState(req, ReturnStatus.QC_PASSED);
        if (req.getResolutionType() != ReturnResolution.REPLACEMENT && req.getResolutionType() != ReturnResolution.EXCHANGE) {
            throw new BusinessException("Replacement completion is only valid for REPLACEMENT or EXCHANGE returns.");
        }

        ProductCatalogResponse catalog = downstreamGateway.findProductById(req.getProductId());
        if (catalog == null || !catalog.active() || catalog.availableQuantity() < req.getQuantity()) {
            throw new BusinessException("Replacement stock is unavailable for " + req.getProductName()
                    + ". Approve a refund resolution instead.");
        }

        ReturnStatus prev = req.getStatus();
        downstreamGateway.purchaseProducts(List.of(new PurchaseRequest(req.getProductId(), req.getQuantity())));
        req.setStatus(ReturnStatus.REPLACEMENT_SHIPPED);
        if (body != null && body.adminNotes() != null) {
            req.setAdminNotes(body.adminNotes());
        }
        ReturnRequest saved = returnRepository.save(req);
        recordHistory(saved.getId(), prev.name(), ReturnStatus.REPLACEMENT_SHIPPED, adminId, "ADMIN",
                "Replacement unit reserved and dispatched for " + req.getRmaNumber());
        audit("RETURN_REPLACEMENT_SHIPPED", saved, prev.name(), "REPLACEMENT_SHIPPED", adminId);
        return toResponse(saved);
    }

    private ReturnRequest getEntity(Long id) {
        return returnRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Return request not found with ID: " + id));
    }

    private BigDecimal computeEffectiveLineUnitPrice(OrderLine line) {
        if (line.getLineTotal() != null && line.getQuantity() > 0) {
            return line.getLineTotal().divide(BigDecimal.valueOf(line.getQuantity()), 2, RoundingMode.HALF_UP);
        }
        return line.getUnitPrice() != null ? line.getUnitPrice().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
    }

    private void requireState(ReturnRequest req, ReturnStatus... allowed) {
        for (ReturnStatus st : allowed) {
            if (req.getStatus() == st) {
                return;
            }
        }
        throw new BusinessException("Action not allowed when return status is " + req.getStatus() + ".");
    }

    private void recordHistory(
            Long returnId,
            String fromStatus,
            ReturnStatus toStatus,
            String actorId,
            String actorRole,
            String notes
    ) {
        historyRepository.save(ReturnStatusHistory.builder()
                .returnId(returnId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .actorId(actorId)
                .actorRole(actorRole)
                .notes(notes)
                .build());
    }

    private ReturnResponse toResponse(ReturnRequest r) {
        List<ReturnHistoryEntry> timeline = historyRepository
                .findAllByReturnIdOrderByCreatedAtAscIdAsc(r.getId()).stream()
                .map(h -> new ReturnHistoryEntry(
                        h.getId(), h.getFromStatus(), h.getToStatus(),
                        h.getActorId(), h.getActorRole(), h.getNotes(), h.getCreatedAt()
                ))
                .toList();
        return new ReturnResponse(
                r.getId(), r.getRmaNumber(), r.getOrderId(), r.getOrderReference(),
                r.getOrderLineId(), r.getProductId(), r.getProductName(), r.getCustomerId(),
                r.getCustomerEmail(), r.getQuantity(), r.getRefundAmount(),
                r.getResolutionType(), r.getReasonCode(), r.getReasonDetails(),
                r.getEvidenceUrl(), r.getStatus(), r.getQcResult(), r.getQcNotes(),
                r.getPickupLabel(), r.getPickupCarrier(), r.getPickupScheduledAt(),
                r.getRefundReferenceId(), r.getCreditNoteNumber(), r.getReplacementOrderId(),
                r.isStockRestored(), r.getReviewedBy(), r.getReviewedAt(), r.getAdminNotes(),
                r.getCreatedAt(), r.getUpdatedAt(), timeline
        );
    }

    private void audit(String action, ReturnRequest req, String beforeState, String afterState, String actorId) {
        if (auditPublisher == null) return;
        auditPublisher.publish(actorId, null, action, "RETURN_REQUEST", req.getRmaNumber(), beforeState, afterState);
    }

    private String requireUser(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authentication is required for returns.");
        }
        return requesterId.trim();
    }

    private void enforceOwnership(String ownerId, String requesterId, String requesterRole) {
        if ("ADMIN".equalsIgnoreCase(requesterRole)) {
            return;
        }
        String userId = requireUser(requesterId);
        if (ownerId == null || !ownerId.equals(userId)) {
            throw new ForbiddenException("You do not have permission to access this return request.");
        }
    }

    private void requireAdmin(String requesterRole) {
        if (!"ADMIN".equalsIgnoreCase(requesterRole)) {
            throw new ForbiddenException("Administrator privileges are required for return workflow actions.");
        }
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }
}
