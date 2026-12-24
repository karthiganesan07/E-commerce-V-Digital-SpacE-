package in.pandac.ecommerce.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import in.pandac.ecommerce.coupon.CouponClient;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidateRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import in.pandac.ecommerce.customer.CustomerClient;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.DownstreamUnavailableException;
import in.pandac.ecommerce.payment.PaymentClient;
import in.pandac.ecommerce.payment.PaymentGatewayResponse;
import in.pandac.ecommerce.payment.PaymentRequest;
import in.pandac.ecommerce.pricing.BulkPricingClient;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteItemRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteResponse;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import in.pandac.ecommerce.product.ProductClient;
import in.pandac.ecommerce.product.PurchaseRequest;
import in.pandac.ecommerce.product.PurchaseResponse;
import in.pandac.ecommerce.product.StockRestoreRequest;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

@Service
@Slf4j
public class DownstreamOrderGateway {

    private final CustomerClient customerClient;
    private final ProductClient productClient;
    private final CouponClient couponClient;
    private final PaymentClient paymentClient;
    private final BulkPricingClient bulkPricingClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;
    private final Retry customerLookupRetry;
    private final ObjectMapper objectMapper;

    public DownstreamOrderGateway(
            CustomerClient customerClient,
            ProductClient productClient,
            CouponClient couponClient,
            PaymentClient paymentClient,
            ObjectProvider<CircuitBreakerFactory<?, ?>> cbFactoryProvider,
            ObjectProvider<RetryRegistry> retryRegistryProvider,
            ObjectMapper objectMapper
    ) {
        this(customerClient, productClient, couponClient, paymentClient, null,
                cbFactoryProvider, retryRegistryProvider, objectMapper);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public DownstreamOrderGateway(
            CustomerClient customerClient,
            ProductClient productClient,
            CouponClient couponClient,
            PaymentClient paymentClient,
            ObjectProvider<BulkPricingClient> bulkPricingClientProvider,
            ObjectProvider<CircuitBreakerFactory<?, ?>> cbFactoryProvider,
            ObjectProvider<RetryRegistry> retryRegistryProvider,
            ObjectMapper objectMapper
    ) {
        this.customerClient = customerClient;
        this.productClient = productClient;
        this.couponClient = couponClient;
        this.paymentClient = paymentClient;
        this.bulkPricingClient = bulkPricingClientProvider != null ? bulkPricingClientProvider.getIfAvailable() : null;
        this.circuitBreakerFactory = cbFactoryProvider.getIfAvailable();
        RetryRegistry registry = retryRegistryProvider.getIfAvailable();
        this.customerLookupRetry = registry != null
                ? registry.retry("customerService")
                : Retry.of("customerService", RetryConfig.custom()
                        .maxAttempts(2)
                        .waitDuration(Duration.ofMillis(150))
                        .ignoreExceptions(BusinessException.class, EntityNotFoundException.class)
                        .build());
        this.objectMapper = objectMapper;
    }

    public CustomerResponse findCustomerById(String customerId) {
        return runWithCircuitBreaker("customerService", "Customer service", () ->
                Retry.decorateSupplier(customerLookupRetry, () -> {
                    try {
                        return customerClient.findCustomerById(customerId)
                                .orElseThrow(() -> new EntityNotFoundException(
                                        "Cannot create order:: No customer exists with ID: " + customerId
                                ));
                    } catch (FeignException ex) {
                        throw translateClientError(ex, "Customer lookup failed");
                    }
                }).get()
        );
    }

    public ProductCatalogResponse findProductById(Integer productId) {
        return runWithCircuitBreaker("productService", "Product service", () -> {
            try {
                return productClient.findById(productId);
            } catch (FeignException ex) {
                throw translateClientError(ex, "Product lookup failed");
            }
        });
    }

    public BulkQuoteResponse quoteBulkPricing(List<BulkQuoteItemRequest> items) {
        if (bulkPricingClient == null || items == null || items.isEmpty()) {
            return null;
        }
        return runWithCircuitBreaker("productService", "Product service", () -> {
            try {
                return bulkPricingClient.quote(new BulkQuoteRequest(items));
            } catch (FeignException ex) {
                throw translateClientError(ex, "Bulk pricing quote failed");
            }
        });
    }

    public List<PurchaseResponse> purchaseProducts(List<PurchaseRequest> items) {
        return runWithCircuitBreaker("productService", "Product service", () -> {
            try {
                return productClient.purchaseProducts(items);
            } catch (FeignException ex) {
                throw translateClientError(ex, "Unable to reserve product inventory");
            }
        });
    }

    public void restoreStock(String orderReference, List<PurchaseRequest> items) {
        StockRestoreRequest request = new StockRestoreRequest(orderReference, items);
        try {
            productClient.restoreStock(request);
            log.info("Saga stock compensation succeeded orderRef={} items={}", orderReference, items.size());
        } catch (FeignException ex) {
            throw translateClientError(ex, "Stock restoration failed for reference: " + orderReference);
        }
    }

    public CouponValidationResponse redeemCoupon(String code, BigDecimal subtotal) {
        return runWithCircuitBreaker("productService", "Product service", () -> {
            try {
                return couponClient.redeem(new CouponValidateRequest(code, subtotal));
            } catch (FeignException ex) {
                throw translateClientError(ex, "Coupon validation failed");
            }
        });
    }

    public PaymentGatewayResponse processPayment(PaymentRequest request, String idempotencyKey) {
        return runWithCircuitBreaker("paymentService", "Payment service", () -> {
            try {
                return paymentClient.requestOrderPayment(idempotencyKey, request);
            } catch (FeignException ex) {
                throw translateClientError(ex, "Payment processing failed");
            }
        });
    }

    public PaymentGatewayResponse findPaymentByIdSafely(
            Integer paymentId,
            String requesterId,
            String requesterRole
    ) {
        if (paymentId == null) {
            return null;
        }
        try {
            return paymentClient.findById(paymentId, requesterId, requesterRole);
        } catch (Exception ex) {
            log.warn("Could not read payment state for reconciliation paymentId={}: {}", paymentId, ex.getMessage());
            return null;
        }
    }

    public PaymentGatewayResponse refundPayment(Integer paymentId, String reason) {
        return refundPayment(paymentId, reason, null, "ADMIN");
    }

    public PaymentGatewayResponse refundPayment(
            Integer paymentId,
            String reason,
            String requesterId,
            String requesterRole
    ) {
        String safeReason = (reason != null && !reason.isBlank()) ? reason : "Order cancelled";
        return runWithCircuitBreaker("paymentService", "Payment service", () -> {
            try {
                return paymentClient.refundPayment(paymentId, requesterId, requesterRole, Map.of("reason", safeReason));
            } catch (FeignException ex) {
                throw translateClientError(ex, "Payment refund failed");
            }
        });
    }

    public PaymentGatewayResponse collectCodPayment(
            Integer orderId,
            String requesterId,
            String requesterRole,
            String collectionReference
    ) {
        Map<String, String> body = (collectionReference != null && !collectionReference.isBlank())
                ? Map.of("collectionReference", collectionReference)
                : Map.of();
        return runWithCircuitBreaker("paymentService", "Payment service", () -> {
            try {
                return paymentClient.collectCodPayment(orderId, requesterId, requesterRole, body);
            } catch (FeignException ex) {
                throw translateClientError(ex, "COD payment collection failed");
            }
        });
    }

    public PaymentGatewayResponse cancelCodPayment(
            Integer orderId,
            String requesterId,
            String requesterRole,
            String reason
    ) {
        Map<String, String> body = (reason != null && !reason.isBlank())
                ? Map.of("reason", reason)
                : Map.of("reason", "COD order cancelled before cash collection");
        return runWithCircuitBreaker("paymentService", "Payment service", () -> {
            try {
                return paymentClient.cancelCodPayment(orderId, requesterId, requesterRole, body);
            } catch (FeignException ex) {
                throw translateClientError(ex, "COD cancellation sync failed");
            }
        });
    }

    private <T> T runWithCircuitBreaker(String cbName, String serviceLabel, Supplier<T> action) {
        if (circuitBreakerFactory == null) {
            return action.get();
        }
        return circuitBreakerFactory.create(cbName).run(
                action::get,
                throwable -> handleFallback(throwable, serviceLabel)
        );
    }

    private <T> T handleFallback(Throwable throwable, String serviceLabel) {
        Throwable root = unwrap(throwable);
        if (root instanceof BusinessException be) {
            throw be;
        }
        if (root instanceof EntityNotFoundException enf) {
            throw enf;
        }
        if (root instanceof FeignException fe && fe.status() >= 400 && fe.status() < 500) {
            throw translateClientError(fe, serviceLabel + " rejected the request");
        }
        log.warn("Resilience4j fallback activated for {} cause={}: {}",
                serviceLabel, root.getClass().getSimpleName(), root.getMessage());
        throw new DownstreamUnavailableException(
                serviceLabel + " is temporarily unavailable. Please try again shortly."
        );
    }

    private Throwable unwrap(Throwable t) {
        Throwable cur = t;
        while ((cur instanceof CompletionException || cur instanceof ExecutionException) && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }

    private RuntimeException translateClientError(FeignException ex, String fallbackMessage) {
        if (ex.status() >= 400 && ex.status() < 500) {
            String message = extractDownstreamMessage(ex, fallbackMessage);
            if (ex.status() == 404) {
                return new EntityNotFoundException(message);
            }
            return new BusinessException(message);
        }
        return ex;
    }

    private String extractDownstreamMessage(FeignException ex, String fallback) {
        String body = ex.contentUTF8();
        if (body != null && !body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("message") && !root.get("message").asText().isBlank()) {
                    return root.get("message").asText();
                }
            } catch (Exception ignored) {
                // Fall back to sanitized generic message
            }
        }
        return fallback;
    }
}
