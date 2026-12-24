package in.pandac.ecommerce.payment;

import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.notification.PaymentNotificationRequest;
import in.pandac.ecommerce.payment.PaymentProvider.PaymentChargeCommand;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayPaymentDetails;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayRefundResult;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class PaymentService {

    public static final List<PaymentStatus> SETTLED_STATUSES = List.of(
            PaymentStatus.SUCCEEDED,
            PaymentStatus.REFUND_PENDING,
            PaymentStatus.REFUND_PROCESSING,
            PaymentStatus.REFUNDED,
            PaymentStatus.REFUND_FAILED
    );

    private final PaymentRepository repository;
    private final PaymentMapper mapper;
    private final PaymentProvider paymentProvider;
    private final NotificationProducer notificationProducer;
    private final RazorpayGateway razorpayGateway;

    public PaymentService(
            PaymentRepository repository,
            PaymentMapper mapper,
            PaymentProvider paymentProvider,
            NotificationProducer notificationProducer
    ) {
        this(repository, mapper, paymentProvider, notificationProducer, null);
    }

    @Autowired
    public PaymentService(
            PaymentRepository repository,
            PaymentMapper mapper,
            PaymentProvider paymentProvider,
            NotificationProducer notificationProducer,
            ObjectProvider<RazorpayGateway> razorpayGatewayProvider
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.paymentProvider = paymentProvider;
        this.notificationProducer = notificationProducer;
        this.razorpayGateway = razorpayGatewayProvider != null ? razorpayGatewayProvider.getIfAvailable() : null;
    }

    public PaymentResponse createPayment(PaymentRequest request, String headerIdempotencyKey) {
        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
        if (idempotencyKey != null) {
            Optional<Payment> existing = repository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                log.info("Returning idempotent payment id={} key={}", existing.get().getId(), idempotencyKey);
                return mapper.toPaymentResponse(existing.get());
            }
        }

        if (request.orderId() != null && repository.existsByOrderIdAndStatusIn(request.orderId(), SETTLED_STATUSES)) {
            throw new ConflictException("Order #" + request.orderId() + " already has a completed payment.");
        }

        if (request.paymentMethod() == PaymentMethod.COD) {
            return createCodPayment(request, idempotencyKey);
        }

        boolean simulateFailure = Boolean.TRUE.equals(request.simulateFailure());
        String customerId = request.customer() != null ? request.customer().id() : null;
        var chargeResult = paymentProvider.charge(new PaymentChargeCommand(
                request.amount(),
                request.paymentMethod(),
                request.orderId(),
                request.orderReference(),
                customerId,
                simulateFailure
        ));

        Payment payment = mapper.toPayment(request);
        payment.setTransactionId(chargeResult.transactionId());
        payment.setIdempotencyKey(idempotencyKey);
        payment.setStatus(chargeResult.status());
        payment.setFailureReason(chargeResult.failureReason());
        payment.setProviderName(chargeResult.providerName());

        Payment saved;
        try {
            saved = repository.save(payment);
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<Payment> existing = repository.findByIdempotencyKey(idempotencyKey);
                if (existing.isPresent()) {
                    return mapper.toPaymentResponse(existing.get());
                }
            }
            throw ex;
        }

        publishNotificationQuietly(new PaymentNotificationRequest(
                saved.getOrderReference(),
                saved.getAmount(),
                saved.getPaymentMethod(),
                request.customer().firstname(),
                request.customer().lastname(),
                request.customer().email(),
                saved.getOrderId(),
                saved.getCustomerId(),
                saved.getStatus().name(),
                saved.getFailureReason(),
                saved.getTransactionId()
        ));

        return mapper.toPaymentResponse(saved);
    }

    @Transactional
    public PaymentResponse createCodPayment(PaymentRequest request, String idempotencyKey) {
        if (request.orderId() != null) {
            Optional<Payment> existingDue = repository.findTopByOrderIdAndStatusOrderByIdDesc(
                    request.orderId(), PaymentStatus.PAYMENT_DUE_ON_DELIVERY);
            if (existingDue.isPresent()) {
                return mapper.toPaymentResponse(existingDue.get());
            }
        }
        String txId = "COD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        Payment payment = mapper.toPayment(request);
        payment.setTransactionId(txId);
        payment.setIdempotencyKey(idempotencyKey);
        payment.setStatus(PaymentStatus.PAYMENT_DUE_ON_DELIVERY);
        payment.setProviderName("CASH_ON_DELIVERY");
        payment.setCurrency("INR");
        Payment saved = repository.save(payment);
        return mapper.toPaymentResponse(saved);
    }

    @Transactional
    public PaymentResponse collectCodPayment(
            Integer orderId,
            String requesterId,
            String requesterRole,
            String collectionReference
    ) {
        if (!isAdmin(requesterRole)) {
            throw new ForbiddenException("Administrator privileges are required to record COD cash collection.");
        }
        if (orderId == null) {
            throw new BusinessException("Order ID is required to record COD collection.");
        }
        List<Payment> payments = repository.findAllByOrderIdOrderByCreatedDateDesc(orderId);
        Optional<Payment> alreadyPaid = payments.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.COD && p.getStatus() == PaymentStatus.SUCCEEDED)
                .findFirst();
        if (alreadyPaid.isPresent()) {
            return mapper.toPaymentResponse(alreadyPaid.get());
        }
        Payment codPayment = payments.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.COD
                        && p.getStatus() == PaymentStatus.PAYMENT_DUE_ON_DELIVERY)
                .findFirst()
                .orElseThrow(() -> new BusinessException("No pending Cash on Delivery payment record found for order #" + orderId + "."));

        codPayment.setStatus(PaymentStatus.SUCCEEDED);
        codPayment.setCollectedAt(LocalDateTime.now());
        codPayment.setCollectedBy(requesterId != null && !requesterId.isBlank() ? requesterId.trim() : "ADMIN");
        codPayment.setCollectionReference(collectionReference != null && !collectionReference.isBlank()
                ? collectionReference.trim()
                : "COD-COLL-" + orderId);
        codPayment.setFailureReason(null);
        Payment saved = repository.save(codPayment);

        publishNotificationQuietly(new PaymentNotificationRequest(
                saved.getOrderReference(),
                saved.getAmount(),
                PaymentMethod.COD,
                "V DigitaL SpacE",
                "Customer",
                "",
                saved.getOrderId(),
                saved.getCustomerId(),
                PaymentStatus.SUCCEEDED.name(),
                null,
                saved.getTransactionId()
        ));
        return mapper.toPaymentResponse(saved);
    }

    @Transactional
    public PaymentResponse cancelUncollectedCodPayment(
            Integer orderId,
            String reason,
            String requesterId,
            String requesterRole
    ) {
        if (orderId == null) {
            throw new BusinessException("Order ID is required.");
        }
        List<Payment> payments = repository.findAllByOrderIdOrderByCreatedDateDesc(orderId);
        Payment codPayment = payments.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.COD)
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("No COD payment record found for order #" + orderId));
        enforceOwnership(codPayment, requesterId, requesterRole, "cancel this COD payment");

        if (codPayment.getStatus() == PaymentStatus.SUCCEEDED) {
            throw new BusinessException("Cash has already been collected for this COD order; initiate a refund instead.");
        }
        if (codPayment.getStatus() == PaymentStatus.FAILED) {
            return mapper.toPaymentResponse(codPayment);
        }
        codPayment.setStatus(PaymentStatus.FAILED);
        codPayment.setFailureReason(reason != null && !reason.isBlank()
                ? reason.trim()
                : "COD order cancelled prior to cash collection");
        return mapper.toPaymentResponse(repository.save(codPayment));
    }

    public List<PaymentResponse> findAll() {
        return repository.findAllByOrderByCreatedDateDesc().stream()
                .map(mapper::toPaymentResponse)
                .toList();
    }

    public List<PaymentResponse> findMyPayments(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authenticated user ID is required.");
        }
        return repository.findAllByCustomerIdOrderByCreatedDateDesc(requesterId).stream()
                .map(mapper::toPaymentResponse)
                .toList();
    }

    public List<PaymentResponse> findByOrderId(Integer orderId, String requesterId, String requesterRole) {
        List<Payment> payments = repository.findAllByOrderIdOrderByCreatedDateDesc(orderId);
        if (!isAdmin(requesterRole)) {
            if (requesterId == null || requesterId.isBlank()) {
                throw new UnauthorizedException("Authenticated user ID is required.");
            }
            boolean hasForeignPayment = payments.stream()
                    .anyMatch(p -> p.getCustomerId() == null || !p.getCustomerId().equals(requesterId));
            if (hasForeignPayment) {
                throw new ForbiddenException("You do not have permission to view payments for this order.");
            }
        }
        return payments.stream()
                .map(mapper::toPaymentResponse)
                .toList();
    }

    public PaymentResponse findById(Integer id, String requesterId, String requesterRole) {
        Payment payment = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found with ID: " + id));
        enforceOwnership(payment, requesterId, requesterRole, "view this payment");
        return mapper.toPaymentResponse(payment);
    }

    public PaymentResponse refundPayment(Integer id, String reason) {
        return refundPayment(id, reason, null, "ADMIN");
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public PaymentResponse refundPayment(Integer id, String reason, String requesterId, String requesterRole) {
        Payment payment = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found with ID: " + id));
        enforceOwnership(payment, requesterId, requesterRole, "refund this payment");

        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            return mapper.toPaymentResponse(payment);
        }
        if (payment.getStatus() != PaymentStatus.SUCCEEDED
                && payment.getStatus() != PaymentStatus.REFUND_PENDING
                && payment.getStatus() != PaymentStatus.REFUND_PROCESSING
                && payment.getStatus() != PaymentStatus.REFUND_FAILED) {
            throw new BusinessException("Only succeeded or retryable refund payments can be refunded.");
        }

        String normalizedReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Refund processed";

        if ("RAZORPAY".equalsIgnoreCase(payment.getProviderName())
                && payment.getRazorpayPaymentId() != null
                && !payment.getRazorpayPaymentId().isBlank()) {
            return processRazorpayRefund(payment, normalizedReason);
        }

        var refundResult = paymentProvider.refund(payment, normalizedReason);
        if (!refundResult.success()) {
            String err = refundResult.failureReason() != null ? refundResult.failureReason() : "Refund rejected by provider.";
            markRefundFailed(payment, err);
            throw new BusinessException("Refund failed: " + err);
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundId(refundResult.refundTransactionId());
        payment.setRefundAmount(payment.getAmount());
        payment.setRefundStatus("PROCESSED");
        payment.setRefundError(null);
        if (payment.getRefundInitiatedAt() == null) {
            payment.setRefundInitiatedAt(LocalDateTime.now());
        }
        payment.setFailureReason(normalizedReason);
        payment.setRefundedAt(LocalDateTime.now());
        Payment saved = repository.save(payment);

        publishNotificationQuietly(new PaymentNotificationRequest(
                saved.getOrderReference(),
                saved.getAmount(),
                saved.getPaymentMethod(),
                "V DigitaL SpacE",
                "Customer",
                "",
                saved.getOrderId(),
                saved.getCustomerId(),
                saved.getStatus().name(),
                normalizedReason,
                refundResult.refundTransactionId(),
                saved.getRefundId(),
                saved.getRefundedAt() != null ? saved.getRefundedAt().toString() : LocalDateTime.now().toString()
        ));

        return mapper.toPaymentResponse(saved);
    }

    private PaymentResponse processRazorpayRefund(Payment payment, String normalizedReason) {
        if (razorpayGateway == null) {
            String msg = "Razorpay gateway client is unavailable.";
            markRefundFailed(payment, msg);
            throw new BusinessException(msg);
        }

        String rzpPaymentId = payment.getRazorpayPaymentId().trim();
        long expectedPaise = toPaise(payment.getAmount());

        // If we already recorded a Razorpay refund ID from an earlier pending call, sync its live status first
        if (payment.getRefundId() != null && !payment.getRefundId().isBlank()
                && (payment.getStatus() == PaymentStatus.REFUND_PENDING
                    || payment.getStatus() == PaymentStatus.REFUND_PROCESSING)) {
            try {
                RazorpayRefundResult synced = razorpayGateway.fetchRefund(rzpPaymentId, payment.getRefundId());
                return applyRazorpayRefundOutcome(payment, synced, normalizedReason);
            } catch (BusinessException ex) {
                String msg = extractBusinessMessage(ex, "Unable to sync Razorpay refund status.");
                log.warn("Could not sync existing refundId={} for paymentId={}: {}", payment.getRefundId(), payment.getId(), msg);
                Optional<PaymentResponse> reconciled = reconcileVanishedPendingRefund(payment, rzpPaymentId, expectedPaise, normalizedReason);
                if (reconciled.isPresent()) {
                    return reconciled.get();
                }
                markRefundFailed(payment, msg);
                throw ex;
            }
        }

        // Verify live payment status on Razorpay before initiating any refund
        RazorpayPaymentDetails remotePayment;
        try {
            remotePayment = razorpayGateway.fetchPayment(rzpPaymentId);
        } catch (BusinessException ex) {
            markRefundFailed(payment, extractBusinessMessage(ex, "Unable to verify Razorpay payment status."));
            throw ex;
        }

        if (remotePayment == null) {
            String msg = "Unable to retrieve Razorpay payment details for " + rzpPaymentId + ".";
            markRefundFailed(payment, msg);
            throw new BusinessException(msg);
        }

        String remoteStatus = remotePayment.status() != null ? remotePayment.status().trim().toLowerCase() : "";
        long alreadyRefundedPaise = Math.max(0L, remotePayment.amountRefundedPaise());
        boolean fullyRefunded = "refunded".equals(remoteStatus)
                || "full".equalsIgnoreCase(remotePayment.refundStatus())
                || (remotePayment.amountInPaise() > 0 && alreadyRefundedPaise >= remotePayment.amountInPaise());

        if (fullyRefunded) {
            RazorpayRefundResult existing = resolveLatestNonFailedRefund(rzpPaymentId, alreadyRefundedPaise, expectedPaise);
            return applyRazorpayRefundOutcome(payment, existing, normalizedReason);
        }

        if ("authorized".equals(remoteStatus) && !remotePayment.captured()) {
            String msg = "Razorpay payment " + rzpPaymentId + " is authorized but not yet captured. Capture or void it before refunding.";
            markRefundFailed(payment, msg);
            throw new BusinessException(msg);
        }

        if (!"captured".equals(remoteStatus) && !remotePayment.captured()) {
            String reasonDetail = remotePayment.errorDescription() != null
                    ? " (" + remotePayment.errorDescription() + ")"
                    : "";
            String msg = "Razorpay payment " + rzpPaymentId + " is in status '" + remoteStatus + "'" + reasonDetail + " and cannot be refunded.";
            markRefundFailed(payment, msg);
            throw new BusinessException(msg);
        }

        long capturedPaise = remotePayment.amountInPaise() > 0 ? remotePayment.amountInPaise() : expectedPaise;
        long remainingPaise = Math.max(0L, capturedPaise - alreadyRefundedPaise);
        if (remainingPaise <= 0L) {
            RazorpayRefundResult existing = resolveLatestNonFailedRefund(rzpPaymentId, capturedPaise, expectedPaise);
            return applyRazorpayRefundOutcome(payment, existing, normalizedReason);
        }

        // Reconcile any previously stored refundId when Razorpay reports zero refunded amount
        if (payment.getRefundId() != null && !payment.getRefundId().isBlank() && alreadyRefundedPaise == 0L) {
            Optional<RazorpayRefundResult> activeOnGateway = findActiveRefundIfListed(rzpPaymentId);
            if (activeOnGateway != null) {
                if (activeOnGateway.isPresent()) {
                    log.info("Reconciling active Razorpay refund id={} for paymentId={} (replacing local refundId={})",
                            activeOnGateway.get().refundId(), payment.getId(), payment.getRefundId());
                    return applyRazorpayRefundOutcome(payment, activeOnGateway.get(), normalizedReason);
                }
                log.warn("Clearing vanished Razorpay refundId={} for paymentId={} (Razorpay reports 0 refunded and 0 active refunds)",
                        payment.getRefundId(), payment.getId());
                payment.setRefundId(null);
                payment.setRefundAmount(null);
                repository.save(payment);
            }
        }

        long refundPaise = Math.min(expectedPaise, remainingPaise);
        String receipt = "DF-REF-" + payment.getId();

        if (payment.getRefundInitiatedAt() == null) {
            payment.setRefundInitiatedAt(LocalDateTime.now());
        }

        RazorpayRefundResult refundResult;
        try {
            refundResult = razorpayGateway.refundPayment(rzpPaymentId, refundPaise, receipt, normalizedReason);
        } catch (BusinessException ex) {
            markRefundFailed(payment, extractBusinessMessage(ex, "Razorpay refund failed."));
            throw ex;
        }

        return applyRazorpayRefundOutcome(payment, refundResult, normalizedReason);
    }

    private String extractBusinessMessage(BusinessException ex, String fallback) {
        if (ex != null && ex.getMsg() != null && !ex.getMsg().isBlank()) {
            return ex.getMsg();
        }
        return (ex != null && ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : fallback;
    }

    private Optional<PaymentResponse> reconcileVanishedPendingRefund(
            Payment payment,
            String rzpPaymentId,
            long expectedPaise,
            String normalizedReason
    ) {
        try {
            RazorpayPaymentDetails remote = razorpayGateway.fetchPayment(rzpPaymentId);
            if (remote == null) {
                return Optional.empty();
            }
            String st = remote.status() != null ? remote.status().trim().toLowerCase() : "";
            long refundedPaise = Math.max(0L, remote.amountRefundedPaise());
            boolean fullyRefunded = "refunded".equals(st)
                    || "full".equalsIgnoreCase(remote.refundStatus())
                    || (remote.amountInPaise() > 0 && refundedPaise >= remote.amountInPaise());
            if (fullyRefunded) {
                RazorpayRefundResult existing = resolveLatestNonFailedRefund(rzpPaymentId, refundedPaise, expectedPaise);
                return Optional.of(applyRazorpayRefundOutcome(payment, existing, normalizedReason));
            }
            if (refundedPaise == 0L) {
                Optional<RazorpayRefundResult> active = findActiveRefundIfListed(rzpPaymentId);
                if (active != null && active.isPresent()) {
                    return Optional.of(applyRazorpayRefundOutcome(payment, active.get(), normalizedReason));
                }
                if (active != null) {
                    log.warn("Clearing vanished pending Razorpay refundId={} for paymentId={}",
                            payment.getRefundId(), payment.getId());
                    payment.setRefundId(null);
                    payment.setRefundAmount(null);
                }
            }
        } catch (Exception ex) {
            log.warn("Fallback reconciliation failed for paymentId={} rzpPaymentId={}: {}",
                    payment.getId(), rzpPaymentId, ex instanceof BusinessException be ? extractBusinessMessage(be, "Lookup error") : ex.getMessage());
        }
        return Optional.empty();
    }

    /**
     * Returns Optional.of(refund) if a non-failed refund exists, Optional.empty() if the list call
     * succeeded with zero non-failed refunds, or null if the gateway lookup failed (caller must keep local state).
     */
    private Optional<RazorpayRefundResult> findActiveRefundIfListed(String rzpPaymentId) {
        try {
            List<RazorpayRefundResult> existing = razorpayGateway.fetchRefundsForPayment(rzpPaymentId);
            if (existing == null) {
                return Optional.empty();
            }
            for (RazorpayRefundResult r : existing) {
                if (!r.isFailed()) {
                    return Optional.of(r);
                }
            }
            return Optional.empty();
        } catch (Exception ex) {
            log.warn("Unable to list Razorpay refunds while reconciling paymentId={}: {}",
                    rzpPaymentId, ex instanceof BusinessException be ? extractBusinessMessage(be, "Lookup error") : ex.getMessage());
            return null;
        }
    }

    private RazorpayRefundResult resolveLatestNonFailedRefund(String rzpPaymentId, long refundedPaise, long expectedPaise) {
        try {
            List<RazorpayRefundResult> existing = razorpayGateway.fetchRefundsForPayment(rzpPaymentId);
            for (RazorpayRefundResult r : existing) {
                if (!r.isFailed()) {
                    return r;
                }
            }
        } catch (Exception ex) {
            log.warn("Could not list refunds for already-refunded paymentId={}: {}", rzpPaymentId, ex.getMessage());
        }
        return new RazorpayRefundResult(
                null,
                rzpPaymentId,
                refundedPaise > 0 ? refundedPaise : expectedPaise,
                "INR",
                "processed",
                null,
                null
        );
    }

    private PaymentResponse applyRazorpayRefundOutcome(
            Payment payment,
            RazorpayRefundResult refundResult,
            String normalizedReason
    ) {
        if (refundResult == null) {
            String msg = "Razorpay refund API returned an empty response.";
            markRefundFailed(payment, msg);
            throw new BusinessException(msg);
        }

        BigDecimal refundAmt = refundResult.amountInPaise() > 0
                ? BigDecimal.valueOf(refundResult.amountInPaise()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : payment.getAmount();

        if (refundResult.refundId() != null && !refundResult.refundId().isBlank()) {
            payment.setRefundId(refundResult.refundId());
        }
        payment.setRefundAmount(refundAmt);
        if (payment.getRefundInitiatedAt() == null) {
            payment.setRefundInitiatedAt(LocalDateTime.now());
        }

        if (refundResult.isFailed()) {
            String err = refundResult.failureReason() != null
                    ? refundResult.failureReason()
                    : "Razorpay marked refund as failed.";
            markRefundFailed(payment, err);
            throw new BusinessException("Razorpay refund failed: " + err);
        }

        if (refundResult.isProcessed()) {
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setRefundStatus("PROCESSED");
            payment.setRefundError(null);
            payment.setFailureReason(normalizedReason);
            payment.setRefundedAt(LocalDateTime.now());
            Payment saved = repository.save(payment);

            publishNotificationQuietly(new PaymentNotificationRequest(
                    saved.getOrderReference(),
                    saved.getRefundAmount() != null ? saved.getRefundAmount() : saved.getAmount(),
                    saved.getPaymentMethod(),
                    "V DigitaL SpacE",
                    "Customer",
                    "",
                    saved.getOrderId(),
                    saved.getCustomerId(),
                    PaymentStatus.REFUNDED.name(),
                    normalizedReason,
                    saved.getRefundId() != null ? saved.getRefundId() : saved.getTransactionId(),
                    saved.getRefundId(),
                    saved.getRefundedAt() != null ? saved.getRefundedAt().toString() : LocalDateTime.now().toString()
            ));
            return mapper.toPaymentResponse(saved);
        }

        // Refund accepted by Razorpay but not yet confirmed processed — do NOT mark REFUNDED!
        boolean processing = "processing".equalsIgnoreCase(refundResult.status());
        payment.setStatus(processing ? PaymentStatus.REFUND_PROCESSING : PaymentStatus.REFUND_PENDING);
        payment.setRefundStatus(processing ? "PROCESSING" : "PENDING");
        payment.setRefundError(null);
        payment.setFailureReason(normalizedReason);
        Payment saved = repository.save(payment);

        publishNotificationQuietly(new PaymentNotificationRequest(
                saved.getOrderReference(),
                saved.getRefundAmount() != null ? saved.getRefundAmount() : saved.getAmount(),
                saved.getPaymentMethod(),
                "V DigitaL SpacE",
                "Customer",
                "",
                saved.getOrderId(),
                saved.getCustomerId(),
                saved.getStatus().name(),
                "Refund initiated on Razorpay (" + saved.getRefundStatus() + ")",
                saved.getRefundId() != null ? saved.getRefundId() : saved.getTransactionId(),
                saved.getRefundId(),
                LocalDateTime.now().toString()
        ));
        return mapper.toPaymentResponse(saved);
    }

    private void markRefundFailed(Payment payment, String errorMessage) {
        String truncated = errorMessage != null && errorMessage.length() > 500
                ? errorMessage.substring(0, 500)
                : errorMessage;
        boolean stateChanged = payment.getStatus() != PaymentStatus.REFUND_FAILED
                || !Objects.equals(truncated, payment.getRefundError());
        payment.setStatus(PaymentStatus.REFUND_FAILED);
        payment.setRefundStatus("FAILED");
        payment.setRefundError(truncated);
        if (payment.getRefundInitiatedAt() == null) {
            payment.setRefundInitiatedAt(LocalDateTime.now());
        }
        Payment saved = repository.save(payment);
        if (stateChanged) {
            publishNotificationQuietly(new PaymentNotificationRequest(
                    saved.getOrderReference(),
                    saved.getRefundAmount() != null ? saved.getRefundAmount() : saved.getAmount(),
                    saved.getPaymentMethod(),
                    "V DigitaL SpacE",
                    "Customer",
                    "",
                    saved.getOrderId(),
                    saved.getCustomerId(),
                    PaymentStatus.REFUND_FAILED.name(),
                    truncated,
                    saved.getRefundId() != null ? saved.getRefundId() : saved.getTransactionId(),
                    saved.getRefundId(),
                    LocalDateTime.now().toString()
            ));
        }
    }

    private long toPaise(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Payment amount must be greater than zero to refund.");
        }
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private void publishNotificationQuietly(PaymentNotificationRequest payload) {
        try {
            notificationProducer.sendNotification(payload);
        } catch (Exception ex) {
            log.warn("Failed to publish payment notification orderRef={} err={}", payload.orderReference(), ex.getMessage());
        }
    }

    private void enforceOwnership(Payment payment, String requesterId, String requesterRole, String action) {
        if (isAdmin(requesterRole)) {
            return;
        }
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authenticated user ID is required.");
        }
        if (payment.getCustomerId() == null || !payment.getCustomerId().equals(requesterId)) {
            throw new ForbiddenException("You do not have permission to " + action + ".");
        }
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        if (bodyKey != null && !bodyKey.isBlank()) {
            return bodyKey.trim();
        }
        return null;
    }

    private boolean isAdmin(String role) {
        return "ADMIN".equalsIgnoreCase(role);
    }
}
