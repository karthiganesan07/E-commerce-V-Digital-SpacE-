package in.pandac.ecommerce.order;

import in.pandac.ecommerce.cod.CodEligibilityService;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.DownstreamUnavailableException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.PaymentDeclinedException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.kafka.OrderConfirmation;
import in.pandac.ecommerce.kafka.OrderProducer;
import in.pandac.ecommerce.kafka.OrderStatusEvent;
import in.pandac.ecommerce.order.OrderPersistenceHelper.SavedOrderWithLines;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
import in.pandac.ecommerce.payment.PaymentRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteItemRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteLineResponse;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteResponse;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import in.pandac.ecommerce.product.PurchaseRequest;
import in.pandac.ecommerce.product.PurchaseResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OrderService {

    private final OrderRepository repository;
    private final OrderLineRepository orderLineRepository;
    private final OrderMapper mapper;
    private final OrderPersistenceHelper persistenceHelper;
    private final DownstreamOrderGateway downstreamGateway;
    private final OrderProducer orderProducer;
    private final CodEligibilityService codEligibilityService;
    private final boolean blockUnverifiedCheckout;

    public OrderService(
            OrderRepository repository,
            OrderLineRepository orderLineRepository,
            OrderMapper mapper,
            OrderPersistenceHelper persistenceHelper,
            DownstreamOrderGateway downstreamGateway,
            OrderProducer orderProducer
    ) {
        this(repository, orderLineRepository, mapper, persistenceHelper, downstreamGateway,
                orderProducer, null, true);
    }

    @Autowired
    public OrderService(
            OrderRepository repository,
            OrderLineRepository orderLineRepository,
            OrderMapper mapper,
            OrderPersistenceHelper persistenceHelper,
            DownstreamOrderGateway downstreamGateway,
            OrderProducer orderProducer,
            ObjectProvider<CodEligibilityService> codEligibilityProvider,
            @Value("${app.auth.block-unverified-checkout:true}") boolean blockUnverifiedCheckout
    ) {
        this.repository = repository;
        this.orderLineRepository = orderLineRepository;
        this.mapper = mapper;
        this.persistenceHelper = persistenceHelper;
        this.downstreamGateway = downstreamGateway;
        this.orderProducer = orderProducer;
        this.codEligibilityService = codEligibilityProvider != null ? codEligibilityProvider.getIfAvailable() : null;
        this.blockUnverifiedCheckout = blockUnverifiedCheckout;
    }

    public OrderResponse createOrder(
            OrderRequest request,
            String headerIdempotencyKey,
            String requesterId,
            String requesterRole
    ) {
        String effectiveCustomerId = resolveCustomerId(request.customerId(), requesterId, requesterRole);
        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());

        if (idempotencyKey != null) {
            Optional<Order> existingOpt = repository.findByIdempotencyKey(idempotencyKey);
            if (existingOpt.isPresent()) {
                return handleIdempotentReplay(existingOpt.get());
            }
        }

        CustomerResponse customer = downstreamGateway.findCustomerById(effectiveCustomerId);
        if (blockUnverifiedCheckout && !customer.isEffectivelyEmailVerified()) {
            throw new ForbiddenException(
                    "Please verify your email address before placing an order. Check your inbox or resend verification from Account.");
        }
        List<PurchaseRequest> aggregatedItems = aggregateItems(request.products());

        String orderReference = (request.reference() != null && !request.reference().isBlank())
                ? request.reference().trim()
                : generateOrderReference();

        List<PurchaseResponse> purchasedProducts = downstreamGateway.purchaseProducts(aggregatedItems);

        BigDecimal baseSubtotal = purchasedProducts.stream()
                .map(p -> (p.price() != null ? p.price() : BigDecimal.ZERO)
                        .multiply(BigDecimal.valueOf(p.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BulkQuoteResponse bulkQuote = quoteBulkPricingSafely(purchasedProducts);
        Map<Integer, BulkQuoteLineResponse> bulkByProductId = new LinkedHashMap<>();
        BigDecimal bulkDiscountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotalAfterBulk = baseSubtotal;
        if (bulkQuote != null) {
            if (bulkQuote.bulkDiscountTotal() != null && bulkQuote.bulkDiscountTotal().compareTo(BigDecimal.ZERO) > 0) {
                bulkDiscountAmount = bulkQuote.bulkDiscountTotal().setScale(2, RoundingMode.HALF_UP);
            }
            if (bulkQuote.subtotalAfterBulk() != null) {
                subtotalAfterBulk = bulkQuote.subtotalAfterBulk().max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            } else {
                subtotalAfterBulk = baseSubtotal.subtract(bulkDiscountAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            }
            if (bulkQuote.lines() != null) {
                for (BulkQuoteLineResponse line : bulkQuote.lines()) {
                    if (line.productId() != null) {
                        bulkByProductId.put(line.productId(), line);
                    }
                }
            }
        }

        BigDecimal couponDiscountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = subtotalAfterBulk;
        String appliedCouponCode = null;

        if (request.couponCode() != null && !request.couponCode().isBlank()) {
            try {
                CouponValidationResponse couponResp = downstreamGateway.redeemCoupon(
                        request.couponCode().trim(), subtotalAfterBulk
                );
                if (couponResp == null || !couponResp.valid()) {
                    throw new BusinessException(couponResp != null ? couponResp.message() : "Coupon is not valid.");
                }
                couponDiscountAmount = couponResp.discountAmount() != null
                        ? couponResp.discountAmount().setScale(2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;
                totalAmount = couponResp.finalTotal() != null
                        ? couponResp.finalTotal().setScale(2, RoundingMode.HALF_UP)
                        : subtotalAfterBulk.subtract(couponDiscountAmount).max(BigDecimal.ZERO);
                appliedCouponCode = couponResp.code();
            } catch (RuntimeException ex) {
                compensateStockSafely(orderReference, aggregatedItems);
                throw ex;
            }
        }

        BigDecimal totalDiscountAmount = bulkDiscountAmount.add(couponDiscountAmount).setScale(2, RoundingMode.HALF_UP);
        ShippingAddress effectiveAddress = resolveShippingAddress(request.shippingAddress(), customer);

        if (request.paymentMethod() == PaymentMethod.COD) {
            try {
                validateCodCheckout(request, effectiveAddress, totalAmount, customer.id(), aggregatedItems);
            } catch (RuntimeException ex) {
                compensateStockSafely(orderReference, aggregatedItems);
                throw ex;
            }
        }

        Order orderEntity = Order.builder()
                .reference(orderReference)
                .idempotencyKey(idempotencyKey)
                .subtotalAmount(baseSubtotal)
                .discountAmount(totalDiscountAmount)
                .bulkDiscountAmount(bulkDiscountAmount)
                .couponCode(appliedCouponCode)
                .totalAmount(totalAmount)
                .paymentMethod(request.paymentMethod())
                .codConfirmed(request.paymentMethod() == PaymentMethod.COD && Boolean.TRUE.equals(request.codConfirmed()))
                .status(OrderStatus.PENDING)
                .customerId(customer.id())
                .shippingStreet(effectiveAddress != null ? effectiveAddress.street() : null)
                .shippingHouseNumber(effectiveAddress != null ? effectiveAddress.houseNumber() : null)
                .shippingZipCode(effectiveAddress != null ? effectiveAddress.zipCode() : null)
                .shippingFullName(effectiveAddress != null ? effectiveAddress.fullName() : null)
                .shippingPhone(effectiveAddress != null ? effectiveAddress.phone() : null)
                .shippingCity(effectiveAddress != null ? effectiveAddress.city() : null)
                .shippingState(effectiveAddress != null ? effectiveAddress.state() : null)
                .shippingCountry(effectiveAddress != null ? effectiveAddress.country() : null)
                .shippingLandmark(effectiveAddress != null ? effectiveAddress.landmark() : null)
                .build();

        SavedOrderWithLines saved;
        try {
            saved = bulkByProductId.isEmpty()
                    ? persistenceHelper.savePendingOrder(orderEntity, purchasedProducts)
                    : persistenceHelper.savePendingOrder(orderEntity, purchasedProducts, bulkByProductId);
        } catch (DataIntegrityViolationException ex) {
            compensateStockSafely(orderReference, aggregatedItems);
            if (idempotencyKey != null) {
                Optional<Order> existing = repository.findByIdempotencyKey(idempotencyKey);
                if (existing.isPresent()) {
                    return handleIdempotentReplay(existing.get());
                }
            }
            throw ex;
        }

        // For Razorpay interactive Checkout.js flow, inventory is reserved in PENDING state and payment completes via /razorpay/verify or webhook.
        if (request.paymentMethod() == PaymentMethod.RAZORPAY) {
            return mapper.toOrderResponse(saved.order(), saved.lines());
        }

        String paymentIdemKey = idempotencyKey != null ? "PAY-" + idempotencyKey : "PAY-" + orderReference;
        PaymentRequest paymentRequest = new PaymentRequest(
                totalAmount,
                request.paymentMethod(),
                saved.order().getId(),
                saved.order().getReference(),
                customer,
                paymentIdemKey,
                Boolean.TRUE.equals(request.simulateFailure())
        );

        PaymentGatewayResponse paymentResponse;
        try {
            paymentResponse = downstreamGateway.processPayment(paymentRequest, paymentIdemKey);
        } catch (DownstreamUnavailableException ex) {
            compensateStockSafely(orderReference, aggregatedItems);
            persistenceHelper.markPaymentFailed(saved.order().getId(), null, ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            compensateStockSafely(orderReference, aggregatedItems);
            persistenceHelper.markPaymentFailed(saved.order().getId(), null, ex.getMessage());
            throw ex;
        }

        boolean paymentAccepted = paymentResponse != null
                && (paymentResponse.isSucceeded()
                    || (request.paymentMethod() == PaymentMethod.COD
                        && "PAYMENT_DUE_ON_DELIVERY".equalsIgnoreCase(paymentResponse.status())));

        if (!paymentAccepted) {
            String failureReason = (paymentResponse != null && paymentResponse.failureReason() != null)
                    ? paymentResponse.failureReason()
                    : "Payment declined by payment provider.";
            Integer failedPaymentId = paymentResponse != null ? paymentResponse.id() : null;
            compensateStockSafely(orderReference, aggregatedItems);
            persistenceHelper.markPaymentFailed(saved.order().getId(), failedPaymentId, failureReason);
            throw new PaymentDeclinedException(failureReason + " Reserved stock has been restored.");
        }

        Order confirmedOrder = persistenceHelper.markConfirmed(saved.order().getId(), paymentResponse.id());
        publishOrderConfirmationQuietly(new OrderConfirmation(
                confirmedOrder.getReference(),
                confirmedOrder.getTotalAmount(),
                confirmedOrder.getPaymentMethod(),
                customer,
                purchasedProducts,
                confirmedOrder.getId()
        ));

        return mapper.toOrderResponse(confirmedOrder, saved.lines());
    }

    public List<OrderResponse> findAllOrders(OrderStatus statusFilter) {
        List<Order> orders = statusFilter != null
                ? repository.findAllByStatusOrderByCreatedDateDesc(statusFilter)
                : repository.findAllByOrderByCreatedDateDesc();
        return mapWithLines(orders);
    }

    public List<OrderResponse> findMyOrders(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authenticated user ID is required.");
        }
        return mapWithLines(repository.findAllByCustomerIdOrderByCreatedDateDesc(requesterId));
    }

    public OrderResponse preparePayment(Integer orderId, String requesterId, String requesterRole) {
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        enforceOwnership(order, requesterId, requesterRole);
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);

        if (order.getStatus() == OrderStatus.PENDING) {
            return mapper.toOrderResponse(order, lines);
        }
        if (order.getStatus() == OrderStatus.PAYMENT_FAILED) {
            List<PurchaseRequest> items = aggregateOrderLines(lines);
            if (!items.isEmpty()) {
                downstreamGateway.purchaseProducts(items);
            }
            Order refreshed = persistenceHelper.prepareRetry(orderId);
            return mapper.toOrderResponse(refreshed, lines);
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessException("Cancelled orders cannot be paid or retried.");
        }
        throw new BusinessException("Order #" + orderId + " is already in status " + order.getStatus() + ".");
    }

    public OrderResponse applyExternalPaymentResult(
            Integer orderId,
            String paymentStatus,
            Integer paymentId,
            String reason
    ) {
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);

        if ("REFUNDED".equalsIgnoreCase(paymentStatus)) {
            if (order.getStatus() == OrderStatus.CANCELLED && "REFUNDED".equalsIgnoreCase(order.getRefundStatus())) {
                return mapper.toOrderResponse(order, lines);
            }
            List<PurchaseRequest> items = aggregateOrderLines(lines);
            if (!items.isEmpty()) {
                downstreamGateway.restoreStock(order.getReference(), items);
            }
            OrderStatus previous = order.getStatus();
            Order cancelled = persistenceHelper.markCancelledRefunded(
                    orderId,
                    "Cancelled after confirmed refund",
                    reason,
                    order.getTotalAmount(),
                    LocalDateTime.now()
            );
            if (previous != OrderStatus.CANCELLED) {
                publishStatusEventQuietly(cancelled, previous, OrderStatus.CANCELLED, "Refund confirmed");
            }
            return mapper.toOrderResponse(cancelled, lines);
        }

        if ("REFUND_PENDING".equalsIgnoreCase(paymentStatus) || "REFUND_PROCESSING".equalsIgnoreCase(paymentStatus)) {
            if (order.getStatus() == OrderStatus.CANCELLED) {
                return mapper.toOrderResponse(order, lines);
            }
            Order updated = persistenceHelper.markRefundPendingOrProcessing(
                    orderId,
                    paymentStatus.toUpperCase(),
                    reason,
                    order.getTotalAmount()
            );
            return mapper.toOrderResponse(updated, lines);
        }

        if ("REFUND_FAILED".equalsIgnoreCase(paymentStatus)) {
            if (order.getStatus() == OrderStatus.CANCELLED) {
                return mapper.toOrderResponse(order, lines);
            }
            Order updated = persistenceHelper.markRefundFailed(
                    orderId,
                    (reason != null && !reason.isBlank()) ? reason : "Refund failed on payment gateway."
            );
            return mapper.toOrderResponse(updated, lines);
        }

        boolean succeeded = "SUCCEEDED".equalsIgnoreCase(paymentStatus);

        if (succeeded) {
            if (order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.PROCESSING
                    || order.getStatus() == OrderStatus.SHIPPED || order.getStatus() == OrderStatus.DELIVERED) {
                return mapper.toOrderResponse(order, lines);
            }
            if (order.getStatus() == OrderStatus.CANCELLED) {
                throw new BusinessException("Cannot confirm payment for a cancelled order: #" + orderId);
            }
            if (order.getStatus() == OrderStatus.PAYMENT_FAILED) {
                List<PurchaseRequest> items = aggregateOrderLines(lines);
                if (!items.isEmpty()) {
                    downstreamGateway.purchaseProducts(items);
                }
            }
            OrderStatus previous = order.getStatus();
            Order confirmed = persistenceHelper.markConfirmed(orderId, paymentId);
            CustomerResponse customer = null;
            try {
                customer = downstreamGateway.findCustomerById(confirmed.getCustomerId());
            } catch (Exception ignored) {
                // Non-blocking customer fetch for confirmation event
            }
            CustomerResponse eventCustomer = customer != null
                    ? customer
                    : new CustomerResponse(confirmed.getCustomerId(), null, null, null);
            List<PurchaseResponse> purchasedLines = lines.stream()
                    .map(l -> new PurchaseResponse(
                            l.getProductId(),
                            l.getProductName(),
                            null,
                            l.getUnitPrice(),
                            l.getQuantity()
                    ))
                    .toList();
            publishOrderConfirmationQuietly(new OrderConfirmation(
                    confirmed.getReference(),
                    confirmed.getTotalAmount(),
                    confirmed.getPaymentMethod(),
                    eventCustomer,
                    purchasedLines,
                    confirmed.getId()
            ));
            publishStatusEventQuietly(confirmed, previous, OrderStatus.CONFIRMED, "Payment verified");
            return mapper.toOrderResponse(confirmed, lines);
        }

        // Handle payment failure cleanly without downgrading already-confirmed or cancelled orders
        if (order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.PROCESSING
                || order.getStatus() == OrderStatus.SHIPPED || order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.CANCELLED) {
            return mapper.toOrderResponse(order, lines);
        }
        String failureReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Payment declined or failed.";
        if (order.getStatus() == OrderStatus.PENDING) {
            String restoreRef = order.getReference() + (paymentId != null ? "#PAY-" + paymentId : "#FAIL");
            compensateStockSafely(restoreRef, aggregateOrderLines(lines));
        }
        OrderStatus previous = order.getStatus();
        Order failed = persistenceHelper.markPaymentFailed(orderId, paymentId, failureReason);
        if (previous != OrderStatus.PAYMENT_FAILED) {
            publishStatusEventQuietly(failed, previous, OrderStatus.PAYMENT_FAILED, failureReason);
        }
        return mapper.toOrderResponse(failed, lines);
    }

    public OrderResponse findById(Integer orderId, String requesterId, String requesterRole) {
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        enforceOwnership(order, requesterId, requesterRole);
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);
        return mapper.toOrderResponse(order, lines);
    }

    public OrderResponse cancelOrder(Integer orderId, String reason, String requesterId, String requesterRole) {
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        enforceOwnership(order, requesterId, requesterRole);

        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return mapper.toOrderResponse(order, lines);
        }
        if (!order.getStatus().isCancellable()) {
            throw new BusinessException("Orders in status " + order.getStatus() + " cannot be cancelled.");
        }

        String normalizedReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Cancelled by user";
        List<PurchaseRequest> items = aggregateOrderLines(lines);

        // For uncollected COD orders, cancel pending payment without issuing any monetary refund
        if (order.getPaymentMethod() == PaymentMethod.COD && order.getCodCollectedAt() == null) {
            if (order.getPaymentId() != null) {
                try {
                    downstreamGateway.cancelCodPayment(order.getId(), requesterId, requesterRole, normalizedReason);
                } catch (Exception ex) {
                    log.warn("Uncollected COD payment cancellation sync warning orderId={}: {}",
                            order.getId(), ex.getMessage());
                }
            }
            if (!items.isEmpty()) {
                downstreamGateway.restoreStock(order.getReference(), items);
            }
            OrderStatus previous = order.getStatus();
            Order cancelled = persistenceHelper.updateStatus(orderId, OrderStatus.CANCELLED, normalizedReason);
            publishStatusEventQuietly(cancelled, previous, OrderStatus.CANCELLED, normalizedReason);
            return mapper.toOrderResponse(cancelled, lines);
        }

        // Process refund BEFORE restoring inventory so failed/pending refunds never corrupt stock or mark order cancelled
        if (order.getPaymentId() != null && order.getStatus() != OrderStatus.PENDING) {
            PaymentGatewayResponse refundResp;
            try {
                refundResp = downstreamGateway.refundPayment(
                        order.getPaymentId(),
                        normalizedReason,
                        requesterId,
                        requesterRole
                );
            } catch (RuntimeException ex) {
                String errMsg = (ex instanceof BusinessException be && be.getMsg() != null && !be.getMsg().isBlank())
                        ? be.getMsg()
                        : (ex.getMessage() != null && !ex.getMessage().isBlank()
                                ? ex.getMessage()
                                : "Refund failed on payment gateway.");
                boolean clearStale = shouldClearStaleRefundId(order, requesterId, requesterRole);
                if (clearStale) {
                    persistenceHelper.markRefundFailed(orderId, errMsg, true);
                } else {
                    persistenceHelper.markRefundFailed(orderId, errMsg);
                }
                throw ex;
            }

            if (refundResp == null) {
                String msg = "Payment service returned an empty refund response.";
                persistenceHelper.markRefundFailed(orderId, msg);
                throw new BusinessException(msg);
            }

            if (refundResp.isRefundPendingOrProcessing()) {
                Order pendingRefund = persistenceHelper.markRefundPendingOrProcessing(
                        orderId,
                        refundResp.status().toUpperCase(),
                        refundResp.refundId(),
                        refundResp.refundAmount() != null ? refundResp.refundAmount() : order.getTotalAmount()
                );
                return mapper.toOrderResponse(pendingRefund, lines);
            }

            if (!refundResp.isRefunded()) {
                String err = (refundResp.refundError() != null && !refundResp.refundError().isBlank())
                        ? refundResp.refundError()
                        : (refundResp.failureReason() != null && !refundResp.failureReason().isBlank()
                                ? refundResp.failureReason()
                                : "Refund was not confirmed by payment provider.");
                persistenceHelper.markRefundFailed(orderId, err);
                throw new BusinessException(err);
            }

            if (!items.isEmpty()) {
                downstreamGateway.restoreStock(order.getReference(), items);
            }
            OrderStatus previous = order.getStatus();
            Order cancelled = persistenceHelper.markCancelledRefunded(
                    orderId,
                    normalizedReason,
                    refundResp.refundId(),
                    refundResp.refundAmount() != null ? refundResp.refundAmount() : order.getTotalAmount(),
                    refundResp.refundedAt()
            );
            publishStatusEventQuietly(cancelled, previous, OrderStatus.CANCELLED, normalizedReason);
            return mapper.toOrderResponse(cancelled, lines);
        }

        if (!items.isEmpty()) {
            downstreamGateway.restoreStock(order.getReference(), items);
        }
        OrderStatus previous = order.getStatus();
        Order cancelled = persistenceHelper.updateStatus(orderId, OrderStatus.CANCELLED, normalizedReason);
        publishStatusEventQuietly(cancelled, previous, OrderStatus.CANCELLED, normalizedReason);
        return mapper.toOrderResponse(cancelled, lines);
    }

    public OrderResponse updateStatus(Integer orderId, OrderStatus nextStatus, String reason) {
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);
        if (order.getStatus() == nextStatus) {
            return mapper.toOrderResponse(order, lines);
        }
        if (!order.getStatus().canAdminTransitionTo(nextStatus)) {
            throw new BusinessException(
                    "Invalid status transition from " + order.getStatus() + " to " + nextStatus + "."
            );
        }
        if (nextStatus == OrderStatus.CANCELLED) {
            return cancelOrder(orderId, reason != null ? reason : "Cancelled by administrator", null, "ADMIN");
        }

        OrderStatus previous = order.getStatus();
        Order updated = persistenceHelper.updateStatus(orderId, nextStatus, reason);
        publishStatusEventQuietly(updated, previous, nextStatus, reason);
        return mapper.toOrderResponse(updated, lines);
    }

    public OrderResponse collectCodOrder(
            Integer orderId,
            String adminId,
            String requesterRole,
            String collectionReference
    ) {
        if (!"ADMIN".equalsIgnoreCase(requesterRole)) {
            throw new ForbiddenException("Administrator privileges are required to record COD collection.");
        }
        Order order = repository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        if (order.getPaymentMethod() != PaymentMethod.COD) {
            throw new BusinessException("Order #" + orderId + " is not a Cash on Delivery order.");
        }
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.PAYMENT_FAILED) {
            throw new BusinessException("Cannot collect COD payment for a cancelled or failed order.");
        }
        downstreamGateway.collectCodPayment(orderId, adminId, "ADMIN", collectionReference);
        Order updated = persistenceHelper.markCodCollected(orderId, adminId, LocalDateTime.now());
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(orderId);
        return mapper.toOrderResponse(updated, lines);
    }

    private BulkQuoteResponse quoteBulkPricingSafely(List<PurchaseResponse> purchasedProducts) {
        if (purchasedProducts == null || purchasedProducts.isEmpty()) {
            return null;
        }
        List<BulkQuoteItemRequest> reqItems = purchasedProducts.stream()
                .filter(p -> p.productId() != null && p.quantity() >= 1)
                .map(p -> new BulkQuoteItemRequest(p.productId(), (int) Math.max(1, Math.round(p.quantity()))))
                .toList();
        if (reqItems.isEmpty()) {
            return null;
        }
        try {
            return downstreamGateway.quoteBulkPricing(reqItems);
        } catch (Exception ex) {
            log.warn("Bulk pricing quote skipped (falling back to catalog unit price): {}", ex.getMessage());
            return null;
        }
    }

    private void validateCodCheckout(
            OrderRequest request,
            ShippingAddress address,
            BigDecimal totalAmount,
            String customerId,
            List<PurchaseRequest> aggregatedItems
    ) {
        if (!Boolean.TRUE.equals(request.codConfirmed())) {
            throw new BusinessException("Please confirm Cash on Delivery terms before placing your order.");
        }
        if (codEligibilityService == null) {
            return;
        }
        List<ProductCatalogResponse> catalogProducts = aggregatedItems.stream()
                .map(item -> {
                    try {
                        return downstreamGateway.findProductById(item.productId());
                    } catch (Exception ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
        var elig = codEligibilityService.evaluate(
                totalAmount,
                address != null ? address.zipCode() : null,
                customerId,
                catalogProducts
        );
        if (!elig.eligible()) {
            throw new BusinessException(String.join(" ", elig.reasons()));
        }
    }

    private OrderResponse handleIdempotentReplay(Order existing) {
        log.info("Returning idempotent order id={} status={} key={}",
                existing.getId(), existing.getStatus(), existing.getIdempotencyKey());
        if (existing.getStatus() == OrderStatus.PAYMENT_FAILED) {
            String msg = existing.getFailureReason() != null
                    ? existing.getFailureReason()
                    : "Order payment previously failed.";
            throw new PaymentDeclinedException(msg + " Reserved stock has been restored.");
        }
        List<OrderLine> lines = orderLineRepository.findAllByOrderId(existing.getId());
        return mapper.toOrderResponse(existing, lines);
    }

    private List<OrderResponse> mapWithLines(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Integer> orderIds = orders.stream().map(Order::getId).toList();
        Map<Integer, List<OrderLine>> linesByOrder = orderLineRepository.findAllByOrderIdIn(orderIds).stream()
                .collect(Collectors.groupingBy(line -> line.getOrder().getId()));
        return orders.stream()
                .map(o -> mapper.toOrderResponse(o, linesByOrder.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    private List<PurchaseRequest> aggregateItems(List<PurchaseRequest> products) {
        Map<Integer, Double> totals = new LinkedHashMap<>();
        for (PurchaseRequest req : products) {
            totals.merge(req.productId(), req.quantity(), Double::sum);
        }
        return totals.entrySet().stream()
                .map(e -> new PurchaseRequest(e.getKey(), e.getValue()))
                .toList();
    }

    private List<PurchaseRequest> aggregateOrderLines(List<OrderLine> lines) {
        Map<Integer, Double> totals = new LinkedHashMap<>();
        for (OrderLine line : lines) {
            if (line.getProductId() != null && line.getQuantity() > 0) {
                totals.merge(line.getProductId(), line.getQuantity(), Double::sum);
            }
        }
        return totals.entrySet().stream()
                .map(e -> new PurchaseRequest(e.getKey(), e.getValue()))
                .toList();
    }

    private boolean shouldClearStaleRefundId(Order order, String requesterId, String requesterRole) {
        if (order.getRefundId() == null || order.getRefundId().isBlank() || order.getPaymentId() == null) {
            return false;
        }
        PaymentGatewayResponse latest = downstreamGateway.findPaymentByIdSafely(
                order.getPaymentId(), requesterId, requesterRole
        );
        return latest != null && (latest.refundId() == null || latest.refundId().isBlank());
    }

    private void compensateStockSafely(String orderReference, List<PurchaseRequest> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        try {
            downstreamGateway.restoreStock(orderReference, items);
        } catch (Exception ex) {
            log.error("CRITICAL: Failed Saga stock compensation orderRef={} err={}", orderReference, ex.getMessage());
        }
    }

    private String resolveCustomerId(String requestCustomerId, String requesterId, String requesterRole) {
        boolean isAdmin = "ADMIN".equalsIgnoreCase(requesterRole);
        if (requesterId != null && !requesterId.isBlank()) {
            if (!isAdmin && requestCustomerId != null && !requestCustomerId.isBlank()
                    && !requesterId.equals(requestCustomerId.trim())) {
                throw new ForbiddenException("You cannot place an order on behalf of another customer.");
            }
            if (isAdmin && requestCustomerId != null && !requestCustomerId.isBlank()) {
                return requestCustomerId.trim();
            }
            return requesterId.trim();
        }
        if (requestCustomerId != null && !requestCustomerId.isBlank()) {
            return requestCustomerId.trim();
        }
        throw new UnauthorizedException("Customer identity is required to place an order.");
    }

    private void enforceOwnership(Order order, String requesterId, String requesterRole) {
        if ("ADMIN".equalsIgnoreCase(requesterRole)) {
            return;
        }
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authenticated user ID is required.");
        }
        if (!requesterId.equals(order.getCustomerId())) {
            throw new ForbiddenException("You do not have permission to access this order.");
        }
    }

    private ShippingAddress resolveShippingAddress(ShippingAddress requested, CustomerResponse customer) {
        if (requested != null && ((requested.street() != null && !requested.street().isBlank())
                || (requested.houseNumber() != null && !requested.houseNumber().isBlank())
                || (requested.zipCode() != null && !requested.zipCode().isBlank()))) {
            return requested;
        }
        if (customer != null && customer.address() != null) {
            return new ShippingAddress(
                    customer.address().street(),
                    customer.address().houseNumber(),
                    customer.address().zipCode()
            );
        }
        return null;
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

    private String generateOrderReference() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss"));
        String suffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        return "ORD-" + ts + "-" + suffix;
    }

    private void publishOrderConfirmationQuietly(OrderConfirmation confirmation) {
        try {
            orderProducer.sendOrderConfirmation(confirmation);
        } catch (Exception ex) {
            log.warn("Failed to publish order confirmation orderRef={} err={}",
                    confirmation.orderReference(), ex.getMessage());
        }
    }

    private void publishStatusEventQuietly(
            Order order,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason
    ) {
        try {
            CustomerResponse customer = null;
            try {
                customer = downstreamGateway.findCustomerById(order.getCustomerId());
            } catch (Exception ignored) {
                // Status event still published cleanly with customerId
            }
            orderProducer.sendOrderStatusUpdate(new OrderStatusEvent(
                    order.getId(),
                    order.getReference(),
                    order.getCustomerId(),
                    customer != null ? customer.firstname() : "V DigitaL SpacE",
                    customer != null ? customer.lastname() : "Customer",
                    customer != null ? customer.email() : "",
                    previousStatus.name(),
                    newStatus.name(),
                    order.getTotalAmount(),
                    reason,
                    LocalDateTime.now()
            ));
        } catch (Exception ex) {
            log.warn("Failed to publish order status event orderRef={} err={}", order.getReference(), ex.getMessage());
        }
    }
}
