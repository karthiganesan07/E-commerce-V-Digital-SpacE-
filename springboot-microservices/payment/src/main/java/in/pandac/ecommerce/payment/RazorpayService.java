package in.pandac.ecommerce.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.notification.PaymentNotificationRequest;
import in.pandac.ecommerce.payment.OrderIntegrationClient.OrderSummary;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderResponse;
import in.pandac.ecommerce.payment.RazorpayDtos.FailRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.RetryRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.VerifyRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.WebhookAckResponse;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayOrderResult;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayPaymentDetails;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RazorpayService {

    public static final String PROVIDER_RAZORPAY = "RAZORPAY";
    private static final String CURRENCY_INR = "INR";

    private final PaymentRepository paymentRepository;
    private final RazorpayWebhookEventRepository webhookEventRepository;
    private final PaymentMapper paymentMapper;
    private final RazorpayProperties properties;
    private final RazorpayGateway razorpayGateway;
    private final OrderIntegrationClient orderClient;
    private final NotificationProducer notificationProducer;
    private final ObjectMapper objectMapper;

    @Transactional
    public CreateRazorpayOrderResponse createRazorpayOrder(
            CreateRazorpayOrderRequest request,
            String headerIdempotencyKey,
            String requesterId,
            String requesterRole
    ) {
        String userId = requireAuthenticatedUser(requesterId);
        ensureRazorpayTestModeReady();

        String idemKey = resolveKey(headerIdempotencyKey, request.idempotencyKey());
        if (idemKey != null) {
            Optional<Payment> byIdem = paymentRepository.findByIdempotencyKey(idemKey);
            if (byIdem.isPresent()) {
                Payment existing = byIdem.get();
                enforcePaymentOwnership(existing, userId, requesterRole);
                if (existing.getStatus() == PaymentStatus.SUCCEEDED) {
                    throw new ConflictException("This payment attempt has already been completed.");
                }
                if (existing.getStatus() == PaymentStatus.PENDING && existing.getRazorpayOrderId() != null) {
                    return toCreateOrderResponse(existing);
                }
            }
        }

        OrderSummary order = orderClient.fetchOrder(request.orderId(), userId, requesterRole);
        enforceOrderOwnership(order, userId, requesterRole);

        if ("COD".equalsIgnoreCase(order.paymentMethod())) {
            throw new BusinessException("Cash on Delivery orders cannot be paid via online Razorpay checkout.");
        }
        if ("CONFIRMED".equalsIgnoreCase(order.status())
                || "PROCESSING".equalsIgnoreCase(order.status())
                || "SHIPPED".equalsIgnoreCase(order.status())
                || "DELIVERED".equalsIgnoreCase(order.status())) {
            throw new ConflictException("Order #" + order.id() + " is already paid and confirmed.");
        }
        if ("CANCELLED".equalsIgnoreCase(order.status())) {
            throw new BusinessException("Cancelled orders cannot be paid.");
        }
        if ("PAYMENT_FAILED".equalsIgnoreCase(order.status())) {
            throw new BusinessException("Previous payment failed. Please retry payment to reserve inventory first.");
        }
        if (paymentRepository.existsByOrderIdAndStatusIn(order.id(), PaymentService.SETTLED_STATUSES)) {
            throw new ConflictException("Order #" + order.id() + " already has a completed payment.");
        }

        BigDecimal trustedAmount = normalizeAmount(order.totalAmount());
        long amountInPaise = toPaise(trustedAmount);

        Optional<Payment> existingPending = paymentRepository.findTopByOrderIdAndStatusOrderByIdDesc(order.id(), PaymentStatus.PENDING);
        if (existingPending.isPresent()) {
            Payment pending = existingPending.get();
            if (PROVIDER_RAZORPAY.equalsIgnoreCase(pending.getProviderName())
                    && pending.getRazorpayOrderId() != null
                    && pending.getAmount() != null
                    && pending.getAmount().compareTo(trustedAmount) == 0) {
                return toCreateOrderResponse(pending);
            }
        }

        RazorpayOrderResult rzpOrder = razorpayGateway.createOrder(
                amountInPaise,
                CURRENCY_INR,
                order.reference(),
                order.id(),
                order.customerId()
        );

        String effectiveIdem = idemKey != null ? idemKey : ("RZP-INIT-" + UUID.randomUUID());
        Payment payment = Payment.builder()
                .amount(trustedAmount)
                .currency(CURRENCY_INR)
                .paymentMethod(PaymentMethod.RAZORPAY)
                .orderId(order.id())
                .orderReference(order.reference())
                .customerId(order.customerId())
                .transactionId("RZP-ORD-" + rzpOrder.razorpayOrderId())
                .razorpayOrderId(rzpOrder.razorpayOrderId())
                .idempotencyKey(effectiveIdem)
                .status(PaymentStatus.PENDING)
                .providerName(PROVIDER_RAZORPAY)
                .build();

        Payment saved;
        try {
            saved = paymentRepository.save(payment);
        } catch (DataIntegrityViolationException ex) {
            Optional<Payment> concurrent = paymentRepository.findByRazorpayOrderId(rzpOrder.razorpayOrderId());
            if (concurrent.isPresent()) {
                return toCreateOrderResponse(concurrent.get());
            }
            throw ex;
        }
        return toCreateOrderResponse(saved);
    }

    @Transactional
    public PaymentResponse verifyAndCompletePayment(
            VerifyRazorpayPaymentRequest request,
            String requesterId,
            String requesterRole
    ) {
        String userId = requireAuthenticatedUser(requesterId);
        ensureRazorpayTestModeReady();

        Payment payment = paymentRepository.findByRazorpayOrderId(request.razorpayOrderId().trim())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Payment record not found for Razorpay order ID: " + request.razorpayOrderId()));

        enforcePaymentOwnership(payment, userId, requesterRole);

        if (!payment.getOrderId().equals(request.orderId())) {
            throw new BusinessException("Razorpay order ID does not belong to V DigitaL SpacE order #" + request.orderId() + ".");
        }

        String rzpPaymentId = request.razorpayPaymentId().trim();
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            if (rzpPaymentId.equals(payment.getRazorpayPaymentId())) {
                log.info("Returning idempotent verified Razorpay payment id={} orderId={}", payment.getId(), payment.getOrderId());
                return paymentMapper.toPaymentResponse(payment);
            }
            throw new ConflictException("Order #" + payment.getOrderId() + " is already paid with a different transaction.");
        }

        if (hasOtherSettledPayment(payment.getOrderId(), payment.getId())) {
            throw new ConflictException("Order #" + payment.getOrderId() + " is already paid by another transaction.");
        }

        Optional<Payment> usedElsewhere = paymentRepository.findByRazorpayPaymentId(rzpPaymentId);
        if (usedElsewhere.isPresent() && !usedElsewhere.get().getId().equals(payment.getId())) {
            throw new ConflictException("Razorpay payment ID is already associated with another payment.");
        }

        OrderSummary order = orderClient.fetchOrder(payment.getOrderId(), userId, requesterRole);
        BigDecimal trustedOrderAmount = normalizeAmount(order.totalAmount());
        if (payment.getAmount() == null || payment.getAmount().compareTo(trustedOrderAmount) != 0) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Order amount mismatch detected during payment verification.");
            paymentRepository.save(payment);
            throw new BusinessException("Order amount mismatch detected. Payment rejected.");
        }

        boolean signatureValid = razorpayGateway.verifyPaymentSignature(
                request.razorpayOrderId().trim(),
                rzpPaymentId,
                request.razorpaySignature().trim()
        );
        if (!signatureValid) {
            payment.setFailureReason("Invalid Razorpay payment signature.");
            paymentRepository.save(payment);
            throw new BusinessException("Invalid Razorpay payment signature.");
        }

        RazorpayPaymentDetails remote = razorpayGateway.fetchPayment(rzpPaymentId);
        long expectedPaise = toPaise(trustedOrderAmount);
        if (remote == null
                || !request.razorpayOrderId().trim().equals(remote.razorpayOrderId())
                || !CURRENCY_INR.equalsIgnoreCase(remote.currency())
                || remote.amountInPaise() != expectedPaise
                || (!"captured".equalsIgnoreCase(remote.status()) && !"authorized".equalsIgnoreCase(remote.status()))) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Razorpay payment details did not match order amount, currency, or captured state.");
            paymentRepository.save(payment);
            throw new BusinessException("Razorpay payment verification failed amount/status consistency checks.");
        }

        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setRazorpayPaymentId(rzpPaymentId);
        payment.setRazorpaySignature(request.razorpaySignature().trim());
        payment.setTransactionId(rzpPaymentId);
        payment.setFailureReason(null);
        Payment saved = paymentRepository.save(payment);

        orderClient.notifyPaymentResult(
                saved.getOrderId(),
                "SUCCEEDED",
                saved.getId(),
                "Verified Razorpay payment " + rzpPaymentId
        );

        publishNotificationQuietly(saved);
        return paymentMapper.toPaymentResponse(saved);
    }

    @Transactional
    public PaymentResponse recordFailedPayment(
            FailRazorpayPaymentRequest request,
            String requesterId,
            String requesterRole
    ) {
        String userId = requireAuthenticatedUser(requesterId);

        Payment payment = resolvePaymentForFailure(request);
        enforcePaymentOwnership(payment, userId, requesterRole);

        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            return paymentMapper.toPaymentResponse(payment);
        }

        String rzpPid = request.razorpayPaymentId() != null && !request.razorpayPaymentId().isBlank()
                ? request.razorpayPaymentId().trim()
                : null;
        String reason = buildFailureReason(request.errorCode(), request.errorDescription());

        if (payment.getStatus() == PaymentStatus.FAILED) {
            return paymentMapper.toPaymentResponse(payment);
        }

        if (rzpPid != null && paymentRepository.findByRazorpayPaymentId(rzpPid).isEmpty()) {
            payment.setRazorpayPaymentId(rzpPid);
            payment.setTransactionId(rzpPid);
        }
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(reason);
        Payment saved = paymentRepository.save(payment);

        // Preserve failed attempt for audit history, but never downgrade or notify failure when the order is already paid
        if (!hasOtherSettledPayment(saved.getOrderId(), saved.getId())) {
            orderClient.notifyPaymentResult(saved.getOrderId(), "FAILED", saved.getId(), reason);
            publishNotificationQuietly(saved);
        } else {
            log.info("Recorded stale failed attempt paymentId={} for already-paid orderId={}; order status untouched",
                    saved.getId(), saved.getOrderId());
        }
        return paymentMapper.toPaymentResponse(saved);
    }

    @Transactional
    public CreateRazorpayOrderResponse retryPayment(
            RetryRazorpayPaymentRequest request,
            String headerIdempotencyKey,
            String requesterId,
            String requesterRole
    ) {
        String userId = requireAuthenticatedUser(requesterId);
        ensureRazorpayTestModeReady();

        orderClient.prepareOrderForPayment(request.orderId(), userId, requesterRole);
        String idem = resolveKey(headerIdempotencyKey, request.idempotencyKey());
        return createRazorpayOrder(
                new CreateRazorpayOrderRequest(request.orderId(), idem),
                idem,
                userId,
                requesterRole
        );
    }

    @Transactional
    public WebhookAckResponse processWebhook(String rawPayload, String signature, String headerEventId) {
        if (rawPayload == null || rawPayload.isBlank()) {
            throw new BusinessException("Webhook payload cannot be empty.");
        }
        if (!razorpayGateway.verifyWebhookSignature(rawPayload, signature)) {
            throw new UnauthorizedException("Invalid Razorpay webhook signature.");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new BusinessException("Malformed Razorpay webhook JSON payload.");
        }

        String event = root.path("event").asText("");
        JsonNode eventEntity = root.path("payload");
        JsonNode paymentEntity = eventEntity.path("payment").path("entity");
        JsonNode orderEntity = eventEntity.path("order").path("entity");
        JsonNode refundEntity = eventEntity.path("refund").path("entity");

        String rzpPaymentId = paymentEntity.path("id").asText("");
        if (rzpPaymentId.isBlank()) {
            rzpPaymentId = refundEntity.path("payment_id").asText("");
        }
        String rzpOrderId = paymentEntity.path("order_id").asText("");
        if (rzpOrderId.isBlank()) {
            rzpOrderId = orderEntity.path("id").asText("");
        }
        String rzpRefundId = refundEntity.path("id").asText("");

        String eventKey = (headerEventId != null && !headerEventId.isBlank())
                ? normalizeEventKey(headerEventId.trim())
                : sha256Hex(event + "|" + rzpOrderId + "|" + rzpPaymentId + "|" + rzpRefundId + "|" + root.path("created_at").asText(""));
        String safeEventType = event.isBlank() ? "unknown" : (event.length() <= 64 ? event : event.substring(0, 64));

        if (webhookEventRepository.existsById(eventKey)) {
            log.info("Ignoring duplicate Razorpay webhook eventKey={} event={} rzpOrderId={}", eventKey, safeEventType, rzpOrderId);
            return new WebhookAckResponse("duplicate_ignored", event, rzpOrderId);
        }

        // Validate amount/currency BEFORE claiming eventKey so rejected mismatches never burn the event ID
        Optional<Payment> orderPaymentOpt = (!event.toLowerCase().startsWith("refund.") && !rzpOrderId.isBlank())
                ? paymentRepository.findByRazorpayOrderId(rzpOrderId)
                : Optional.empty();
        if (orderPaymentOpt.isPresent()
                && ("payment.captured".equalsIgnoreCase(event) || "order.paid".equalsIgnoreCase(event))) {
            Payment payment = orderPaymentOpt.get();
            long webhookPaise = paymentEntity.has("amount") ? paymentEntity.path("amount").asLong(-1L)
                    : orderEntity.path("amount").asLong(-1L);
            String webhookCurr = paymentEntity.path("currency").asText(orderEntity.path("currency").asText(CURRENCY_INR));
            long expectedPaise = toPaise(normalizeAmount(payment.getAmount()));

            if (webhookPaise != expectedPaise || !CURRENCY_INR.equalsIgnoreCase(webhookCurr)) {
                log.warn("Rejected webhook due to amount/currency mismatch rzpOrderId={} expected={} got={}",
                        rzpOrderId, expectedPaise, webhookPaise);
                throw new BusinessException("Webhook payment amount or currency mismatch.");
            }
        }

        // Claim eventKey atomically before executing side effects to prevent concurrent duplicate processing races
        try {
            webhookEventRepository.saveAndFlush(RazorpayWebhookEvent.builder()
                    .eventKey(eventKey)
                    .eventType(safeEventType)
                    .razorpayOrderId(truncate(rzpOrderId, 128))
                    .razorpayPaymentId(truncate(rzpPaymentId, 128))
                    .processedAt(LocalDateTime.now())
                    .build());
        } catch (DataIntegrityViolationException ex) {
            log.info("Ignoring concurrent duplicate Razorpay webhook eventKey={} event={}", eventKey, safeEventType);
            return new WebhookAckResponse("duplicate_ignored", event, rzpOrderId);
        }

        if (event.toLowerCase().startsWith("refund.")) {
            handleRefundWebhook(event, rzpPaymentId, rzpRefundId, refundEntity);
        } else if (orderPaymentOpt.isPresent()) {
            Payment payment = orderPaymentOpt.get();
            if ("payment.captured".equalsIgnoreCase(event) || "order.paid".equalsIgnoreCase(event)) {
                if (!PaymentService.SETTLED_STATUSES.contains(payment.getStatus())) {
                    if (hasOtherSettledPayment(payment.getOrderId(), payment.getId())) {
                        log.warn("Duplicate captured webhook ignored for already-paid orderId={} paymentId={} rzpPaymentId={}",
                                payment.getOrderId(), payment.getId(), rzpPaymentId);
                    } else {
                        if (!rzpPaymentId.isBlank()) {
                            payment.setRazorpayPaymentId(rzpPaymentId);
                            payment.setTransactionId(rzpPaymentId);
                        }
                        payment.setStatus(PaymentStatus.SUCCEEDED);
                        payment.setFailureReason(null);
                        Payment saved = paymentRepository.save(payment);
                        orderClient.notifyPaymentResult(
                                saved.getOrderId(),
                                "SUCCEEDED",
                                saved.getId(),
                                "Confirmed via Razorpay webhook (" + event + ")"
                        );
                        publishNotificationQuietly(saved);
                    }
                }
            } else if ("payment.failed".equalsIgnoreCase(event)) {
                if (payment.getStatus() == PaymentStatus.PENDING) {
                    String reason = buildFailureReason(
                            paymentEntity.path("error_code").asText(null),
                            paymentEntity.path("error_description").asText("Payment failed notification from Razorpay.")
                    );
                    if (!rzpPaymentId.isBlank() && paymentRepository.findByRazorpayPaymentId(rzpPaymentId).isEmpty()) {
                        payment.setRazorpayPaymentId(rzpPaymentId);
                        payment.setTransactionId(rzpPaymentId);
                    }
                    payment.setStatus(PaymentStatus.FAILED);
                    payment.setFailureReason(reason);
                    Payment saved = paymentRepository.save(payment);
                    if (!hasOtherSettledPayment(saved.getOrderId(), saved.getId())) {
                        orderClient.notifyPaymentResult(saved.getOrderId(), "FAILED", saved.getId(), reason);
                        publishNotificationQuietly(saved);
                    } else {
                        log.info("Out-of-order payment.failed webhook preserved on attempt paymentId={} without downgrading already-paid orderId={}",
                                saved.getId(), saved.getOrderId());
                    }
                }
            }
        }

        return new WebhookAckResponse("processed", event, rzpOrderId);
    }

    private void handleRefundWebhook(String event, String rzpPaymentId, String rzpRefundId, JsonNode refundEntity) {
        Optional<Payment> opt = Optional.empty();
        if (rzpPaymentId != null && !rzpPaymentId.isBlank()) {
            opt = paymentRepository.findByRazorpayPaymentId(rzpPaymentId.trim());
        }
        if (opt.isEmpty() && rzpRefundId != null && !rzpRefundId.isBlank()) {
            opt = paymentRepository.findByRefundId(rzpRefundId.trim());
        }
        if (opt.isEmpty()) {
            log.info("No local payment matched Razorpay refund webhook event={} refundId={}", event, rzpRefundId);
            return;
        }
        Payment payment = opt.get();
        // Never downgrade a refund that is already confirmed REFUNDED
        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            log.info("Ignoring out-of-order refund webhook event={} for already-refunded paymentId={}", event, payment.getId());
            return;
        }

        long refundPaise = refundEntity.path("amount").asLong(-1L);
        if (refundPaise > 0) {
            payment.setRefundAmount(BigDecimal.valueOf(refundPaise).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
        }
        if (rzpRefundId != null && !rzpRefundId.isBlank()) {
            payment.setRefundId(rzpRefundId.trim());
        }
        if (payment.getRefundInitiatedAt() == null) {
            payment.setRefundInitiatedAt(LocalDateTime.now());
        }

        if ("refund.processed".equalsIgnoreCase(event)) {
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setRefundStatus("PROCESSED");
            payment.setRefundError(null);
            payment.setRefundedAt(LocalDateTime.now());
            Payment saved = paymentRepository.save(payment);
            orderClient.notifyPaymentResult(
                    saved.getOrderId(),
                    "REFUNDED",
                    saved.getId(),
                    saved.getRefundId() != null ? saved.getRefundId() : "Refund confirmed via webhook"
            );
            publishNotificationQuietly(saved);
        } else if ("refund.failed".equalsIgnoreCase(event)) {
            String err = refundEntity.path("error_description").asText("Refund failed on Razorpay.");
            String truncated = err.length() > 500 ? err.substring(0, 500) : err;
            if (payment.getStatus() == PaymentStatus.REFUND_FAILED
                    && truncated.equals(payment.getRefundError())
                    && (rzpRefundId == null || rzpRefundId.isBlank() || rzpRefundId.trim().equals(payment.getRefundId()))) {
                return;
            }
            payment.setStatus(PaymentStatus.REFUND_FAILED);
            payment.setRefundStatus("FAILED");
            payment.setRefundError(truncated);
            Payment saved = paymentRepository.save(payment);
            orderClient.notifyPaymentResult(saved.getOrderId(), "REFUND_FAILED", saved.getId(), truncated);
            publishNotificationQuietly(saved);
        } else if ("refund.created".equalsIgnoreCase(event)) {
            // Do not downgrade REFUND_PROCESSING or REFUND_FAILED on late/out-of-order refund.created events
            if (payment.getStatus() != PaymentStatus.SUCCEEDED && payment.getStatus() != PaymentStatus.REFUND_PENDING) {
                log.info("Ignoring out-of-order refund.created webhook for paymentId={} status={}",
                        payment.getId(), payment.getStatus());
                return;
            }
            payment.setStatus(PaymentStatus.REFUND_PROCESSING);
            payment.setRefundStatus("PROCESSING");
            Payment saved = paymentRepository.save(payment);
            orderClient.notifyPaymentResult(
                    saved.getOrderId(),
                    "REFUND_PROCESSING",
                    saved.getId(),
                    saved.getRefundId() != null ? saved.getRefundId() : "Refund processing on Razorpay"
            );
            publishNotificationQuietly(saved);
        }
    }

    private Payment resolvePaymentForFailure(FailRazorpayPaymentRequest request) {
        if (request.razorpayOrderId() != null && !request.razorpayOrderId().isBlank()) {
            return paymentRepository.findByRazorpayOrderId(request.razorpayOrderId().trim())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Payment record not found for Razorpay order ID: " + request.razorpayOrderId()));
        }
        return paymentRepository.findTopByOrderIdAndStatusOrderByIdDesc(request.orderId(), PaymentStatus.PENDING)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No pending Razorpay payment found for order #" + request.orderId()));
    }

    private CreateRazorpayOrderResponse toCreateOrderResponse(Payment p) {
        BigDecimal amt = normalizeAmount(p.getAmount());
        return new CreateRazorpayOrderResponse(
                p.getId(),
                p.getOrderId(),
                p.getOrderReference(),
                p.getRazorpayOrderId(),
                amt,
                toPaise(amt),
                p.getCurrency() != null ? p.getCurrency() : CURRENCY_INR,
                properties.getKeyId(),
                p.getStatus().name(),
                properties.isTestMode() ? "TEST" : "LIVE"
        );
    }

    private void ensureRazorpayTestModeReady() {
        if (!properties.isConfigured()) {
            throw new BusinessException("Razorpay credentials are not configured.");
        }
        if (!properties.isTestMode()) {
            throw new BusinessException("V DigitaL SpacE accepts Razorpay Test Mode transactions only.");
        }
    }

    private String requireAuthenticatedUser(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authentication is required for Razorpay checkout.");
        }
        return requesterId.trim();
    }

    private void enforcePaymentOwnership(Payment payment, String requesterId, String requesterRole) {
        if ("ADMIN".equalsIgnoreCase(requesterRole)) {
            return;
        }
        if (payment.getCustomerId() == null || !payment.getCustomerId().equals(requesterId)) {
            throw new ForbiddenException("You do not have permission to modify or verify this payment.");
        }
    }

    private void enforceOrderOwnership(OrderSummary order, String requesterId, String requesterRole) {
        if ("ADMIN".equalsIgnoreCase(requesterRole)) {
            return;
        }
        if (order.customerId() == null || !order.customerId().equals(requesterId)) {
            throw new ForbiddenException("You do not have permission to pay for this order.");
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Trusted order total must be greater than zero.");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private long toPaise(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private String buildFailureReason(String code, String desc) {
        String c = (code != null && !code.isBlank()) ? "[" + code.trim() + "] " : "";
        String d = (desc != null && !desc.isBlank()) ? desc.trim() : "Payment cancelled or failed in Razorpay Checkout.";
        String combined = c + d;
        return combined.length() <= 500 ? combined : combined.substring(0, 500);
    }

    private boolean hasOtherSettledPayment(Integer orderId, Integer excludedPaymentId) {
        if (orderId == null) {
            return false;
        }
        return excludedPaymentId != null
                ? paymentRepository.existsByOrderIdAndIdNotAndStatusIn(orderId, excludedPaymentId, PaymentService.SETTLED_STATUSES)
                : paymentRepository.existsByOrderIdAndStatusIn(orderId, PaymentService.SETTLED_STATUSES);
    }

    private String resolveKey(String headerKey, String bodyKey) {
        if (headerKey != null && !headerKey.isBlank()) return headerKey.trim();
        if (bodyKey != null && !bodyKey.isBlank()) return bodyKey.trim();
        return null;
    }

    private void publishNotificationQuietly(Payment payment) {
        try {
            boolean isRefund = payment.getStatus().name().startsWith("REFUND");
            BigDecimal displayAmount = isRefund && payment.getRefundAmount() != null
                    ? payment.getRefundAmount()
                    : payment.getAmount();
            String reason = payment.getStatus() == PaymentStatus.REFUND_FAILED
                    ? payment.getRefundError()
                    : payment.getFailureReason();
            String txRef = isRefund && payment.getRefundId() != null && !payment.getRefundId().isBlank()
                    ? payment.getRefundId()
                    : payment.getTransactionId();
            String refundDate = payment.getRefundedAt() != null
                    ? payment.getRefundedAt().toString()
                    : (isRefund ? LocalDateTime.now().toString() : null);

            notificationProducer.sendNotification(new PaymentNotificationRequest(
                    payment.getOrderReference(),
                    displayAmount,
                    payment.getPaymentMethod(),
                    "V DigitaL SpacE",
                    "Customer",
                    "",
                    payment.getOrderId(),
                    payment.getCustomerId(),
                    payment.getStatus().name(),
                    reason,
                    txRef,
                    payment.getRefundId(),
                    refundDate
            ));
        } catch (Exception ex) {
            log.warn("Failed publishing Razorpay notification orderRef={} err={}", payment.getOrderReference(), ex.getMessage());
        }
    }

    private String normalizeEventKey(String rawKey) {
        return rawKey.length() <= 128 ? rawKey : sha256Hex(rawKey);
    }

    private String truncate(String val, int max) {
        if (val == null || val.isBlank()) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }
}
