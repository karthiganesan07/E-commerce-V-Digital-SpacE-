package in.pandac.ecommerce.cod;

import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CodEligibilityService {

    private static final List<OrderStatus> EXCLUDED_COD_COUNT_STATUSES =
            List.of(OrderStatus.CANCELLED, OrderStatus.PAYMENT_FAILED);

    private final CodPolicyProperties policy;
    private final OrderRepository orderRepository;

    public CodEligibilityResponse evaluate(
            BigDecimal orderAmount,
            String zipCode,
            String customerId,
            Collection<ProductCatalogResponse> products
    ) {
        List<String> reasons = new ArrayList<>();
        if (!policy.isEnabled()) {
            reasons.add("Cash on Delivery is currently disabled.");
        }
        BigDecimal minAmt = policy.getMinOrderAmount() != null ? policy.getMinOrderAmount() : BigDecimal.ZERO;
        BigDecimal maxAmt = policy.getMaxOrderAmount() != null ? policy.getMaxOrderAmount() : new BigDecimal("50000.00");

        if (orderAmount == null || orderAmount.compareTo(minAmt) < 0) {
            reasons.add("Cash on Delivery requires a minimum order total of INR " + minAmt.toPlainString() + ".");
        }
        if (orderAmount != null && orderAmount.compareTo(maxAmt) > 0) {
            reasons.add("Cash on Delivery is allowed up to INR " + maxAmt.toPlainString() + " per order.");
        }

        String pin = zipCode != null ? zipCode.trim() : "";
        String regex = policy.getAllowedPinRegex();
        if (pin.isEmpty() || (regex != null && !regex.isBlank() && !Pattern.matches(regex, pin))) {
            reasons.add("Enter a valid 6-digit Indian PIN code for Cash on Delivery eligibility.");
        } else if (policy.getBlockedPinPrefixes() != null) {
            for (String prefix : policy.getBlockedPinPrefixes()) {
                if (prefix != null && !prefix.isBlank() && pin.startsWith(prefix.trim())) {
                    reasons.add("Cash on Delivery is not serviceable in PIN code " + pin + ".");
                    break;
                }
            }
        }

        if (products != null && policy.getDisallowedCategories() != null && !policy.getDisallowedCategories().isEmpty()) {
            for (ProductCatalogResponse p : products) {
                if (p == null) continue;
                String cat = p.categoryName() != null ? p.categoryName().trim().toLowerCase(Locale.ROOT) : "";
                String sub = p.subcategoryName() != null ? p.subcategoryName().trim().toLowerCase(Locale.ROOT) : "";
                boolean blocked = policy.getDisallowedCategories().stream()
                        .filter(c -> c != null && !c.isBlank())
                        .map(c -> c.trim().toLowerCase(Locale.ROOT))
                        .anyMatch(c -> cat.contains(c) || sub.contains(c));
                if (blocked) {
                    reasons.add("Cart contains item (" + p.name() + ") not eligible for Cash on Delivery.");
                    break;
                }
            }
        }

        int activeUnpaid = 0;
        if (customerId != null && !customerId.isBlank()) {
            activeUnpaid = (int) orderRepository.countByCustomerIdAndPaymentMethodAndCodCollectedAtIsNullAndStatusNotIn(
                    customerId, PaymentMethod.COD, EXCLUDED_COD_COUNT_STATUSES
            );
            if (activeUnpaid >= policy.getMaxActiveUnpaidCodOrdersPerCustomer()) {
                reasons.add("Maximum limit of " + policy.getMaxActiveUnpaidCodOrdersPerCustomer()
                        + " active uncollected COD orders reached.");
            }
        }

        return new CodEligibilityResponse(
                reasons.isEmpty(),
                reasons,
                minAmt,
                maxAmt,
                activeUnpaid,
                policy.getMaxActiveUnpaidCodOrdersPerCustomer()
        );
    }

    public record CodEligibilityRequest(
            BigDecimal amount,
            String zipCode,
            List<Integer> productIds
    ) {}

    public record CodEligibilityResponse(
            boolean eligible,
            List<String> reasons,
            BigDecimal minOrderAmount,
            BigDecimal maxOrderAmount,
            int activeUnpaidCodOrders,
            int maxActiveUnpaidCodOrders
    ) {}
}
