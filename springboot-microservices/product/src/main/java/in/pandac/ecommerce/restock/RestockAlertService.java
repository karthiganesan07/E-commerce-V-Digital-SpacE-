package in.pandac.ecommerce.restock;

import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
public class RestockAlertService {

    private final RestockSubscriptionRepository subscriptionRepository;
    private final ProductRepository productRepository;
    private final RestockProducer restockProducer;

    public RestockAlertService(
            RestockSubscriptionRepository subscriptionRepository,
            ProductRepository productRepository
    ) {
        this(subscriptionRepository, productRepository, null);
    }

    @Autowired
    public RestockAlertService(
            RestockSubscriptionRepository subscriptionRepository,
            ProductRepository productRepository,
            RestockProducer restockProducer
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.productRepository = productRepository;
        this.restockProducer = restockProducer;
    }

    @Transactional
    public RestockDtos.RestockSubscriptionResponse subscribe(
            Integer productId,
            String customerId,
            String customerEmail,
            boolean notifyInApp,
            boolean notifyEmail
    ) {
        String cid = requireCustomerId(customerId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID: " + productId));
        if (!product.isActive()) {
            throw new IllegalArgumentException("Inactive products cannot be subscribed for restock alerts.");
        }

        LocalDateTime now = LocalDateTime.now();
        Optional<RestockSubscription> existingOpt = subscriptionRepository.findByCustomerIdAndProductId(cid, productId);
        RestockSubscription entity = existingOpt.map(existing -> {
            existing.setStatus(RestockSubscriptionStatus.ACTIVE);
            existing.setNotifyInApp(notifyInApp);
            existing.setNotifyEmail(notifyEmail);
            if (customerEmail != null && !customerEmail.isBlank()) {
                existing.setCustomerEmail(customerEmail.trim());
            }
            existing.setUpdatedAt(now);
            return existing;
        }).orElseGet(() -> RestockSubscription.builder()
                .customerId(cid)
                .customerEmail(customerEmail != null && !customerEmail.isBlank() ? customerEmail.trim() : null)
                .productId(productId)
                .notifyInApp(notifyInApp)
                .notifyEmail(notifyEmail)
                .status(RestockSubscriptionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());

        RestockSubscription saved = subscriptionRepository.save(entity);
        return toResponse(saved, product);
    }

    @Transactional
    public RestockDtos.RestockSubscriptionResponse unsubscribe(Integer productId, String customerId) {
        String cid = requireCustomerId(customerId);
        RestockSubscription sub = subscriptionRepository.findByCustomerIdAndProductId(cid, productId)
                .orElseThrow(() -> new EntityNotFoundException("No restock subscription found for product ID: " + productId));
        sub.setStatus(RestockSubscriptionStatus.UNSUBSCRIBED);
        sub.setUpdatedAt(LocalDateTime.now());
        RestockSubscription saved = subscriptionRepository.save(sub);
        Product product = productRepository.findById(productId).orElse(null);
        return toResponse(saved, product);
    }

    @Transactional(readOnly = true)
    public List<RestockDtos.RestockSubscriptionResponse> listMySubscriptions(String customerId) {
        String cid = requireCustomerId(customerId);
        List<RestockSubscription> subs = subscriptionRepository
                .findAllByCustomerIdAndStatusNotOrderByUpdatedAtDesc(cid, RestockSubscriptionStatus.UNSUBSCRIBED);
        if (subs.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = subs.stream().map(RestockSubscription::getProductId).distinct().toList();
        Map<Integer, Product> productsById = productRepository.findAllByIdInOrderById(ids).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
        return subs.stream()
                .map(s -> toResponse(s, productsById.get(s.getProductId())))
                .toList();
    }

    /**
     * Fires notifications ONLY when a product transitions from unavailable (prevQty <= 0)
     * to available (newQty > 0), preventing duplicate spam on normal stock adjustments.
     */
    @Transactional
    public int notifySubscribersOnRestock(Product product, double prevQty, double newQty) {
        if (product == null || !product.isActive()) {
            return 0;
        }
        if (prevQty > 0.0 || newQty <= 0.0) {
            return 0;
        }
        List<RestockSubscription> activeSubs = subscriptionRepository
                .findAllByProductIdAndStatus(product.getId(), RestockSubscriptionStatus.ACTIVE);
        if (activeSubs.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        int dispatched = 0;
        for (RestockSubscription sub : activeSubs) {
            sub.setStatus(RestockSubscriptionStatus.NOTIFIED);
            sub.setNotifiedAt(now);
            sub.setUpdatedAt(now);
            dispatched++;
        }
        subscriptionRepository.saveAll(activeSubs);

        if (restockProducer != null) {
            for (RestockSubscription sub : activeSubs) {
                if (!sub.isNotifyInApp() && !sub.isNotifyEmail()) {
                    continue;
                }
                restockProducer.sendRestockEvent(new RestockNotificationEvent(
                        sub.getId(),
                        sub.getCustomerId(),
                        sub.isNotifyEmail() ? sub.getCustomerEmail() : null,
                        product.getId(),
                        product.getSku(),
                        product.getName(),
                        product.getImageUrl(),
                        newQty,
                        product.getEffectivePrice(),
                        sub.isNotifyEmail(),
                        now
                ));
            }
        }
        log.info("Notified {} subscriber(s) for restocked productId={} sku={} ({} -> {})",
                dispatched, product.getId(), product.getSku(), prevQty, newQty);
        return dispatched;
    }

    private RestockDtos.RestockSubscriptionResponse toResponse(RestockSubscription sub, Product product) {
        return new RestockDtos.RestockSubscriptionResponse(
                sub.getId(),
                sub.getProductId(),
                product != null ? product.getSku() : null,
                product != null ? product.getName() : "Product #" + sub.getProductId(),
                product != null ? product.getImageUrl() : null,
                product != null ? product.getEffectivePrice() : null,
                product != null ? product.getAvailableQuantity() : 0.0,
                product != null && product.isActive(),
                sub.getStatus().name(),
                sub.isNotifyInApp(),
                sub.isNotifyEmail(),
                sub.getCreatedAt(),
                sub.getNotifiedAt()
        );
    }

    private String requireCustomerId(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new UnauthorizedException("Authentication required to manage restock alerts.");
        }
        return customerId.trim();
    }
}
