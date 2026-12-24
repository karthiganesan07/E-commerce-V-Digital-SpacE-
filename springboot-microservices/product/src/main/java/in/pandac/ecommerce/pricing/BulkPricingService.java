package in.pandac.ecommerce.pricing;

import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.pricing.BulkPricingDtos.*;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BulkPricingService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAX_PERCENTAGE = new BigDecimal("90.00");

    private final BulkPricingRuleRepository ruleRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public List<BulkPricingRuleResponse> listAllRules(String requesterRole) {
        requireAdmin(requesterRole);
        List<BulkPricingRule> rules = ruleRepository.findAllByOrderByActiveDescPriorityDescMinQuantityAscIdAsc();
        return hydrateRules(rules);
    }

    @Transactional
    public BulkPricingRuleResponse createRule(BulkPricingRuleRequest req, String requesterRole) {
        requireAdmin(requesterRole);
        validateRuleInput(req, null);
        LocalDateTime now = LocalDateTime.now();
        BulkPricingRule entity = BulkPricingRule.builder()
                .name(req.name().trim())
                .productId(req.productId())
                .categoryId(req.categoryId())
                .minQuantity(req.minQuantity())
                .maxQuantity(req.maxQuantity())
                .discountType(req.discountType())
                .discountValue(req.discountValue().setScale(2, RoundingMode.HALF_UP))
                .validFrom(req.validFrom())
                .validTo(req.validTo())
                .priority(req.priority() != null ? req.priority() : (req.productId() != null ? 50 : 10))
                .active(req.active() == null || req.active())
                .createdAt(now)
                .updatedAt(now)
                .build();
        BulkPricingRule saved = ruleRepository.save(entity);
        return hydrateRules(List.of(saved)).get(0);
    }

    @Transactional
    public BulkPricingRuleResponse updateRule(Long id, BulkPricingRuleRequest req, String requesterRole) {
        requireAdmin(requesterRole);
        BulkPricingRule existing = ruleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bulk pricing rule not found with ID: " + id));
        validateRuleInput(req, id);

        existing.setName(req.name().trim());
        existing.setProductId(req.productId());
        existing.setCategoryId(req.categoryId());
        existing.setMinQuantity(req.minQuantity());
        existing.setMaxQuantity(req.maxQuantity());
        existing.setDiscountType(req.discountType());
        existing.setDiscountValue(req.discountValue().setScale(2, RoundingMode.HALF_UP));
        existing.setValidFrom(req.validFrom());
        existing.setValidTo(req.validTo());
        if (req.priority() != null) {
            existing.setPriority(req.priority());
        }
        if (req.active() != null) {
            existing.setActive(req.active());
        }
        existing.setUpdatedAt(LocalDateTime.now());
        BulkPricingRule saved = ruleRepository.save(existing);
        return hydrateRules(List.of(saved)).get(0);
    }

    @Transactional
    public BulkPricingRuleResponse toggleRule(Long id, Boolean active, String requesterRole) {
        requireAdmin(requesterRole);
        BulkPricingRule existing = ruleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bulk pricing rule not found with ID: " + id));
        boolean nextActive = active != null ? active : !existing.isActive();
        if (nextActive) {
            checkOverlaps(
                    existing.getProductId(),
                    existing.getCategoryId(),
                    existing.getMinQuantity(),
                    existing.getMaxQuantity(),
                    existing.getValidFrom(),
                    existing.getValidTo(),
                    existing.getPriority(),
                    existing.getId()
            );
        }
        existing.setActive(nextActive);
        existing.setUpdatedAt(LocalDateTime.now());
        return hydrateRules(List.of(ruleRepository.save(existing))).get(0);
    }

    @Transactional
    public void deleteRule(Long id, String requesterRole) {
        requireAdmin(requesterRole);
        BulkPricingRule existing = ruleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bulk pricing rule not found with ID: " + id));
        ruleRepository.delete(existing);
    }

    @Transactional(readOnly = true)
    public List<ProductBulkTierPreview> getProductTiers(Integer productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID: " + productId));
        BigDecimal base = safeBasePrice(product);
        if (base.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        List<BulkPricingRule> active = findApplicableRulesSorted(product, now);
        // Group distinct tier breakpoints by minQuantity, picking winning rule at each breakpoint
        Map<Integer, ProductBulkTierPreview> byMinQty = new LinkedHashMap<>();
        List<Integer> minBreakpoints = active.stream()
                .map(BulkPricingRule::getMinQuantity)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();

        for (Integer bp : minBreakpoints) {
            Optional<BulkPricingRule> best = resolveWinningRule(product, bp, active, now);
            if (best.isEmpty()) continue;
            BulkPricingRule r = best.get();
            BigDecimal bulkUnit = computeUnitPrice(base, r);
            BigDecimal savings = base.subtract(bulkUnit).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            if (savings.compareTo(BigDecimal.ZERO) <= 0) continue;
            int pct = base.compareTo(BigDecimal.ZERO) > 0
                    ? savings.multiply(HUNDRED).divide(base, 0, RoundingMode.HALF_UP).intValue()
                    : 0;
            byMinQty.put(bp, new ProductBulkTierPreview(
                    r.getId(),
                    r.getName(),
                    r.getMinQuantity(),
                    r.getMaxQuantity(),
                    r.getDiscountType(),
                    r.getDiscountValue(),
                    bulkUnit,
                    savings,
                    pct
            ));
        }
        return new ArrayList<>(byMinQty.values());
    }

    @Transactional(readOnly = true)
    public BulkQuoteResponse quoteCartOrOrder(BulkQuoteRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            return new BulkQuoteResponse(
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    List.of()
            );
        }
        Map<Integer, Integer> qtyByProduct = new LinkedHashMap<>();
        for (BulkQuoteItemRequest item : request.items()) {
            if (item == null || item.productId() == null || item.quantity() == null || item.quantity() <= 0) continue;
            qtyByProduct.merge(item.productId(), item.quantity(), Integer::sum);
        }
        if (qtyByProduct.isEmpty()) {
            return new BulkQuoteResponse(
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    List.of()
            );
        }

        List<Product> products = productRepository.findAllByIdInOrderById(new ArrayList<>(qtyByProduct.keySet()));
        Map<Integer, Product> byId = products.stream().collect(Collectors.toMap(Product::getId, p -> p));
        LocalDateTime now = LocalDateTime.now();

        BigDecimal baseSubtotal = BigDecimal.ZERO;
        BigDecimal subtotalAfterBulk = BigDecimal.ZERO;
        BigDecimal bulkDiscountTotal = BigDecimal.ZERO;
        List<BulkQuoteLineResponse> lineResponses = new ArrayList<>();

        for (Map.Entry<Integer, Integer> entry : qtyByProduct.entrySet()) {
            Product product = byId.get(entry.getKey());
            if (product == null) continue;
            int qty = entry.getValue();
            BigDecimal baseUnit = safeBasePrice(product);
            List<BulkPricingRule> candidates = findApplicableRulesSorted(product, now);
            Optional<BulkPricingRule> winner = resolveWinningRule(product, qty, candidates, now);

            BigDecimal bulkUnit = winner.map(r -> computeUnitPrice(baseUnit, r)).orElse(baseUnit);
            BigDecimal unitDisc = baseUnit.subtract(bulkUnit).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = bulkUnit.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal baseLineTotal = baseUnit.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineSavings = baseLineTotal.subtract(lineTotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            baseSubtotal = baseSubtotal.add(baseLineTotal);
            subtotalAfterBulk = subtotalAfterBulk.add(lineTotal);
            bulkDiscountTotal = bulkDiscountTotal.add(lineSavings);

            lineResponses.add(new BulkQuoteLineResponse(
                    product.getId(),
                    qty,
                    baseUnit,
                    bulkUnit,
                    unitDisc,
                    lineTotal,
                    lineSavings,
                    winner.map(BulkPricingRule::getId).orElse(null),
                    winner.map(BulkPricingRule::getName).orElse(null)
            ));
        }

        return new BulkQuoteResponse(
                baseSubtotal.setScale(2, RoundingMode.HALF_UP),
                bulkDiscountTotal.setScale(2, RoundingMode.HALF_UP),
                subtotalAfterBulk.setScale(2, RoundingMode.HALF_UP),
                lineResponses
        );
    }

    public BigDecimal computeUnitPrice(BigDecimal basePrice, BulkPricingRule rule) {
        if (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (rule == null || rule.getDiscountValue() == null) {
            return basePrice.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal discounted;
        if (rule.getDiscountType() == BulkDiscountType.PERCENTAGE) {
            BigDecimal pct = rule.getDiscountValue().min(MAX_PERCENTAGE).max(BigDecimal.ZERO);
            BigDecimal factor = HUNDRED.subtract(pct).divide(HUNDRED, 6, RoundingMode.HALF_UP);
            discounted = basePrice.multiply(factor);
        } else {
            discounted = basePrice.subtract(rule.getDiscountValue());
        }
        return discounted.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private List<BulkPricingRule> findApplicableRulesSorted(Product product, LocalDateTime now) {
        List<Integer> categoryIds = new ArrayList<>();
        if (product.getCategory() != null && product.getCategory().getId() != null) {
            categoryIds.add(product.getCategory().getId());
        }
        if (product.getSubcategory() != null && product.getSubcategory().getId() != null) {
            categoryIds.add(product.getSubcategory().getId());
        }
        if (categoryIds.isEmpty()) {
            categoryIds.add(-1);
        }
        List<BulkPricingRule> raw = ruleRepository.findCandidateRules(product.getId(), categoryIds);
        return raw.stream().filter(r -> isWithinDates(r, now)).toList();
    }

    private Optional<BulkPricingRule> resolveWinningRule(
            Product product,
            int quantity,
            List<BulkPricingRule> candidates,
            LocalDateTime now
    ) {
        Integer subId = product.getSubcategory() != null ? product.getSubcategory().getId() : null;
        return candidates.stream()
                .filter(r -> r.isActive() && isWithinDates(r, now))
                .filter(r -> r.getMinQuantity() != null && quantity >= r.getMinQuantity())
                .filter(r -> r.getMaxQuantity() == null || quantity <= r.getMaxQuantity())
                .min(Comparator
                        .<BulkPricingRule>comparingInt(r -> scopeRank(r, product.getId(), subId))
                        .thenComparing(Comparator.comparing(BulkPricingRule::getPriority, Comparator.nullsFirst(Comparator.naturalOrder())).reversed())
                        .thenComparing(Comparator.comparing(BulkPricingRule::getMinQuantity).reversed())
                        .thenComparing(BulkPricingRule::getId, Comparator.nullsLast(Comparator.naturalOrder())));
    }

    private int scopeRank(BulkPricingRule r, Integer productId, Integer subId) {
        if (r.getProductId() != null && r.getProductId().equals(productId)) {
            return 0; // Product-level rule always takes highest precedence
        }
        if (subId != null && r.getCategoryId() != null && r.getCategoryId().equals(subId)) {
            return 1; // Subcategory beats top-level parent category
        }
        return 2; // Top-level category
    }

    private boolean isWithinDates(BulkPricingRule r, LocalDateTime now) {
        if (r.getValidFrom() != null && now.isBefore(r.getValidFrom())) {
            return false;
        }
        if (r.getValidTo() != null && now.isAfter(r.getValidTo())) {
            return false;
        }
        return true;
    }

    private void validateRuleInput(BulkPricingRuleRequest req, Long excludeId) {
        boolean hasProduct = req.productId() != null;
        boolean hasCategory = req.categoryId() != null;
        if (hasProduct == hasCategory) {
            throw new IllegalArgumentException("Specify either productId OR categoryId (not both or neither).");
        }
        if (hasProduct && !productRepository.existsById(req.productId())) {
            throw new EntityNotFoundException("Product not found with ID: " + req.productId());
        }
        if (hasCategory && !categoryRepository.existsById(req.categoryId())) {
            throw new EntityNotFoundException("Category not found with ID: " + req.categoryId());
        }
        if (req.maxQuantity() != null && req.maxQuantity() < req.minQuantity()) {
            throw new IllegalArgumentException("maxQuantity cannot be less than minQuantity.");
        }
        if (req.validFrom() != null && req.validTo() != null && req.validTo().isBefore(req.validFrom())) {
            throw new IllegalArgumentException("validTo must be after validFrom.");
        }
        if (req.discountType() == BulkDiscountType.PERCENTAGE
                && req.discountValue().compareTo(MAX_PERCENTAGE) > 0) {
            throw new IllegalArgumentException("Percentage bulk discount cannot exceed 90.00%.");
        }
        boolean willBeActive = req.active() == null || req.active();
        if (willBeActive) {
            int effPriority = req.priority() != null ? req.priority() : (hasProduct ? 50 : 10);
            checkOverlaps(req.productId(), req.categoryId(), req.minQuantity(), req.maxQuantity(),
                    req.validFrom(), req.validTo(), effPriority, excludeId);
        }
    }

    private void checkOverlaps(
            Integer productId,
            Integer categoryId,
            Integer minQ,
            Integer maxQ,
            LocalDateTime from,
            LocalDateTime to,
            Integer priority,
            Long excludeId
    ) {
        List<BulkPricingRule> existing = ruleRepository.findAllByActiveTrueOrderByPriorityDescMinQuantityAscIdAsc();
        for (BulkPricingRule other : existing) {
            if (excludeId != null && excludeId.equals(other.getId())) continue;
            if (!Objects.equals(productId, other.getProductId())) continue;
            if (!Objects.equals(categoryId, other.getCategoryId())) continue;
            if (!Objects.equals(priority, other.getPriority())) continue;

            int oMin = other.getMinQuantity();
            int oMax = other.getMaxQuantity() != null ? other.getMaxQuantity() : Integer.MAX_VALUE;
            int nMax = maxQ != null ? maxQ : Integer.MAX_VALUE;
            boolean qtyOverlaps = minQ <= oMax && oMin <= nMax;
            boolean dateOverlaps = datesOverlap(from, to, other.getValidFrom(), other.getValidTo());
            if (qtyOverlaps && dateOverlaps) {
                throw new ConflictException(
                        "Ambiguous overlapping bulk pricing rule at the same priority with rule '" + other.getName() + "'."
                );
            }
        }
    }

    private boolean datesOverlap(LocalDateTime aStart, LocalDateTime aEnd, LocalDateTime bStart, LocalDateTime bEnd) {
        if (aStart != null && bEnd != null && aStart.isAfter(bEnd)) return false;
        if (bStart != null && aEnd != null && bStart.isAfter(aEnd)) return false;
        return true;
    }

    private BigDecimal safeBasePrice(Product p) {
        BigDecimal eff = p.getEffectivePrice();
        return eff != null ? eff.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private List<BulkPricingRuleResponse> hydrateRules(List<BulkPricingRule> rules) {
        if (rules.isEmpty()) return List.of();
        List<Integer> pIds = rules.stream().map(BulkPricingRule::getProductId).filter(Objects::nonNull).distinct().toList();
        List<Integer> cIds = rules.stream().map(BulkPricingRule::getCategoryId).filter(Objects::nonNull).distinct().toList();
        Map<Integer, String> pNames = pIds.isEmpty() ? Map.of()
                : productRepository.findAllByIdInOrderById(pIds).stream()
                .collect(Collectors.toMap(Product::getId, Product::getName));
        Map<Integer, String> cNames = cIds.isEmpty() ? Map.of()
                : categoryRepository.findAllById(cIds).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));

        return rules.stream().map(r -> new BulkPricingRuleResponse(
                r.getId(),
                r.getName(),
                r.getProductId(),
                r.getProductId() != null ? pNames.getOrDefault(r.getProductId(), "Product #" + r.getProductId()) : null,
                r.getCategoryId(),
                r.getCategoryId() != null ? cNames.getOrDefault(r.getCategoryId(), "Category #" + r.getCategoryId()) : null,
                r.getMinQuantity(),
                r.getMaxQuantity(),
                r.getDiscountType(),
                r.getDiscountValue(),
                r.getValidFrom(),
                r.getValidTo(),
                r.getPriority(),
                r.isActive(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        )).toList();
    }

    private void requireAdmin(String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Administrator privileges are required to manage bulk pricing rules.");
        }
    }
}
