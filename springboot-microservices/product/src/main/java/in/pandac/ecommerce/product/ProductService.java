package in.pandac.ecommerce.product;

import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ProductPurchaseException;
import in.pandac.ecommerce.restock.RestockAlertService;
import in.pandac.ecommerce.review.ProductReviewRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Slf4j
public class ProductService {

    private final ProductRepository repository;
    private final CategoryRepository categoryRepository;
    private final StockMovementLedgerRepository ledgerRepository;
    private final ProductReviewRepository reviewRepository;
    private final ProductMapper mapper;
    private final RestockAlertService restockAlertService;

    public ProductService(
            ProductRepository repository,
            CategoryRepository categoryRepository,
            StockMovementLedgerRepository ledgerRepository,
            ProductReviewRepository reviewRepository,
            ProductMapper mapper
    ) {
        this(repository, categoryRepository, ledgerRepository, reviewRepository, mapper, null);
    }

    @Autowired
    public ProductService(
            ProductRepository repository,
            CategoryRepository categoryRepository,
            StockMovementLedgerRepository ledgerRepository,
            ProductReviewRepository reviewRepository,
            ProductMapper mapper,
            RestockAlertService restockAlertService
    ) {
        this.repository = repository;
        this.categoryRepository = categoryRepository;
        this.ledgerRepository = ledgerRepository;
        this.reviewRepository = reviewRepository;
        this.mapper = mapper;
        this.restockAlertService = restockAlertService;
    }

    @Transactional
    public Integer createProduct(ProductRequest request) {
        validatePricing(request.price(), request.discountPrice());
        Category subcategory = resolveSubcategory(request.subcategoryId());
        Category category = resolveTopCategory(request.categoryId(), subcategory);
        if (subcategory == null && category.getParent() != null) {
            subcategory = category;
            category = category.getParent();
        }

        if (request.sku() != null && !request.sku().isBlank()
                && repository.existsBySkuIgnoreCase(request.sku().trim())) {
            throw new ConflictException("SKU already exists: " + request.sku().trim().toUpperCase());
        }

        Product product = mapper.toProduct(request, category, subcategory);
        return repository.save(product).getId();
    }

    @Transactional
    public ProductResponse updateProduct(Integer id, ProductRequest request) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID:: " + id));
        validatePricing(request.price(), request.discountPrice());
        Category subcategory = resolveSubcategory(request.subcategoryId());
        Category category = resolveTopCategory(request.categoryId(), subcategory);
        if (subcategory == null && category.getParent() != null) {
            subcategory = category;
            category = category.getParent();
        }

        if (request.sku() != null && !request.sku().isBlank()) {
            String sku = request.sku().trim().toUpperCase();
            if (repository.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
                throw new ConflictException("SKU already exists: " + sku);
            }
            product.setSku(sku);
        }

        double previousQty = product.getAvailableQuantity();
        product.setName(request.name().trim());
        if (request.brand() != null) {
            product.setBrand(request.brand().isBlank() ? null : request.brand().trim());
        }
        product.setDescription(request.description().trim());
        product.setAvailableQuantity(request.availableQuantity());
        product.setPrice(request.price());
        product.setDiscountPrice(request.discountPrice());
        if (request.specifications() != null) {
            product.setSpecifications(request.specifications().isBlank() ? null : request.specifications().trim());
        }
        if (request.featured() != null) {
            product.setFeatured(request.featured());
        }
        product.setCategory(category);
        product.setSubcategory(subcategory);
        if (request.imageUrl() != null) {
            product.setImageUrl(request.imageUrl().isBlank() ? null : request.imageUrl().trim());
        }
        if (request.lowStockThreshold() != null) {
            product.setLowStockThreshold(request.lowStockThreshold());
        }
        if (request.active() != null) {
            product.setActive(request.active());
        }
        product.setUpdatedAt(LocalDateTime.now());
        Product saved = repository.save(product);
        if (restockAlertService != null) {
            restockAlertService.notifySubscribersOnRestock(saved, previousQty, saved.getAvailableQuantity());
        }
        return enrichSingle(saved);
    }

    @Transactional
    public void softDeleteProduct(Integer id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID:: " + id));
        product.setActive(false);
        product.setUpdatedAt(LocalDateTime.now());
        repository.save(product);
    }

    @Transactional
    public ProductResponse restoreProduct(Integer id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID:: " + id));
        product.setActive(true);
        product.setUpdatedAt(LocalDateTime.now());
        return enrichSingle(repository.save(product));
    }

    @Transactional(readOnly = true)
    public ProductResponse findById(Integer id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID:: " + id));
        return enrichSingle(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> findAll() {
        return enrichList(repository.findAll(buildSpec(null, null, null, null, null, null, null, null, false), Sort.by("id").ascending()));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> searchList(
            String search,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            String sortBy,
            boolean includeInactive
    ) {
        return searchList(search, category, null, null, null, minPrice, maxPrice, stock, sortBy, includeInactive);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> searchList(
            String search,
            String category,
            String subcategory,
            String brand,
            Boolean featured,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            String sortBy,
            boolean includeInactive
    ) {
        Sort sort = parseSort(sortBy);
        List<Integer> ftsIds = resolveFullTextCandidateIds(search);
        List<Product> products = repository.findAll(
                buildSpec(search, ftsIds, category, subcategory, brand, featured, minPrice, maxPrice, stock, includeInactive),
                sort
        );
        if (shouldSortByFtsRelevance(search, sortBy, ftsIds)) {
            products = sortByFtsRank(products, ftsIds);
        }
        return enrichList(products);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductResponse> searchPaged(
            String search,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            String sortBy,
            boolean includeInactive,
            int page,
            int size
    ) {
        return searchPaged(search, category, null, null, null, minPrice, maxPrice, stock, sortBy, includeInactive, page, size);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductResponse> searchPaged(
            String search,
            String category,
            String subcategory,
            String brand,
            Boolean featured,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            String sortBy,
            boolean includeInactive,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<Integer> ftsIds = resolveFullTextCandidateIds(search);
        Specification<Product> spec = buildSpec(
                search, ftsIds, category, subcategory, brand, featured, minPrice, maxPrice, stock, includeInactive
        );
        List<ProductResponse> content;
        long totalElements;
        int totalPages;
        boolean first;
        boolean last;
        if (shouldSortByFtsRelevance(search, sortBy, ftsIds)) {
            List<Product> allMatches = sortByFtsRank(repository.findAll(spec), ftsIds);
            totalElements = allMatches.size();
            totalPages = Math.max(1, (int) Math.ceil((double) totalElements / safeSize));
            int fromIdx = Math.min(safePage * safeSize, allMatches.size());
            int toIdx = Math.min(fromIdx + safeSize, allMatches.size());
            content = enrichList(allMatches.subList(fromIdx, toIdx));
            first = safePage == 0;
            last = safePage >= totalPages - 1;
        } else {
            Page<Product> result = repository.findAll(spec, PageRequest.of(safePage, safeSize, parseSort(sortBy)));
            content = enrichList(result.getContent());
            totalElements = result.getTotalElements();
            totalPages = result.getTotalPages();
            first = result.isFirst();
            last = result.isLast();
        }
        return new PagedResponse<>(
                content,
                safePage,
                safeSize,
                totalElements,
                totalPages,
                first,
                last
        );
    }

    public List<ProductResponse> findLowStockProducts() {
        return enrichList(repository.findLowStockProducts());
    }

    @Transactional(rollbackFor = ProductPurchaseException.class)
    public List<ProductPurchaseResponse> purchaseProducts(List<ProductPurchaseRequest> request) {
        if (request == null || request.isEmpty()) {
            throw new ProductPurchaseException("Purchase request cannot be empty");
        }
        // Aggregate duplicate productIds safely
        Map<Integer, Double> requestedQtyByProduct = new LinkedHashMap<>();
        for (ProductPurchaseRequest item : request) {
            requestedQtyByProduct.merge(item.productId(), item.quantity(), Double::sum);
        }

        List<Integer> productIds = new ArrayList<>(requestedQtyByProduct.keySet());
        List<Product> storedProducts = repository.findAllByIdInOrderById(productIds);
        if (productIds.size() != storedProducts.size()) {
            throw new ProductPurchaseException("One or more products does not exist");
        }

        List<ProductPurchaseResponse> purchasedProducts = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Product product : storedProducts) {
            if (!product.isActive()) {
                throw new ProductPurchaseException("Product is no longer active with ID:: " + product.getId());
            }
            double qty = requestedQtyByProduct.get(product.getId());
            if (product.getAvailableQuantity() < qty) {
                throw new ProductPurchaseException(
                        "Insufficient stock quantity for product with ID:: " + product.getId()
                );
            }
            product.setAvailableQuantity(product.getAvailableQuantity() - qty);
            product.setSalesCount(product.getSalesCount() + Math.max(1L, Math.round(qty)));
            product.setUpdatedAt(now);
            repository.save(product);
            purchasedProducts.add(mapper.toproductPurchaseResponse(product, qty));
        }
        return purchasedProducts;
    }

    @Transactional
    public void restoreStock(StockRestoreRequest request) {
        String orderRef = request.orderReference().trim();
        Map<Integer, Double> qtyByProduct = new LinkedHashMap<>();
        for (ProductPurchaseRequest item : request.items()) {
            qtyByProduct.merge(item.productId(), item.quantity(), Double::sum);
        }

        List<Product> products = repository.findAllByIdInOrderById(new ArrayList<>(qtyByProduct.keySet()));
        LocalDateTime now = LocalDateTime.now();
        for (Product product : products) {
            if (ledgerRepository.existsByOrderReferenceAndProductIdAndMovementType(orderRef, product.getId(), "RESTORE")) {
                log.info("Idempotent stock restore skipped orderReference={} productId={}", orderRef, product.getId());
                continue;
            }
            double qty = qtyByProduct.get(product.getId());
            double previousQty = product.getAvailableQuantity();
            product.setAvailableQuantity(previousQty + qty);
            product.setSalesCount(Math.max(0L, product.getSalesCount() - Math.max(1L, Math.round(qty))));
            product.setUpdatedAt(now);
            Product saved = repository.save(product);

            ledgerRepository.save(StockMovementLedger.builder()
                    .orderReference(orderRef)
                    .productId(product.getId())
                    .movementType("RESTORE")
                    .quantity(qty)
                    .createdAt(now)
                    .build());
            if (restockAlertService != null) {
                restockAlertService.notifySubscribersOnRestock(saved, previousQty, saved.getAvailableQuantity());
            }
            log.info("Stock restored orderReference={} productId={} qty={}", orderRef, product.getId(), qty);
        }
    }

    private void validatePricing(BigDecimal price, BigDecimal discountPrice) {
        if (discountPrice != null) {
            if (discountPrice.compareTo(BigDecimal.ZERO) <= 0
                    || (price != null && discountPrice.compareTo(price) >= 0)) {
                throw new IllegalArgumentException(
                        "Discount price must be greater than zero and lower than the regular price.");
            }
        }
    }

    private Category resolveSubcategory(Integer subcategoryId) {
        if (subcategoryId == null) {
            return null;
        }
        return categoryRepository.findById(subcategoryId)
                .orElseThrow(() -> new EntityNotFoundException("Subcategory not found with ID: " + subcategoryId));
    }

    private Category resolveTopCategory(Integer categoryId, Category subcategory) {
        Category requested = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new EntityNotFoundException("Category not found with ID: " + categoryId));
        if (subcategory != null && subcategory.getParent() != null
                && !subcategory.getParent().getId().equals(requested.getId())) {
            throw new IllegalArgumentException(
                    "Subcategory '" + subcategory.getName() + "' does not belong to category '" + requested.getName() + "'.");
        }
        return requested;
    }

    private Specification<Product> buildSpec(
            String search,
            List<Integer> ftsCandidateIds,
            String category,
            String subcategory,
            String brand,
            Boolean featured,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            boolean includeInactive
    ) {
        return (root, query, cb) -> {
            Join<Product, Category> catJoin = root.join("category", JoinType.LEFT);
            Join<Category, Category> catParentJoin = catJoin.join("parent", JoinType.LEFT);
            Join<Product, Category> subJoin = root.join("subcategory", JoinType.LEFT);
            Join<Category, Category> subParentJoin = subJoin.join("parent", JoinType.LEFT);

            List<Predicate> predicates = new ArrayList<>();
            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            if (search != null && !search.isBlank()) {
                String normalized = search.trim();
                String pattern = "%" + normalized.toLowerCase() + "%";
                Predicate likePredicate = cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(cb.coalesce(catJoin.get("name"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(subJoin.get("name"), "")), pattern)
                );
                if (ftsCandidateIds != null && !ftsCandidateIds.isEmpty()) {
                    predicates.add(cb.or(root.get("id").in(ftsCandidateIds), likePredicate));
                } else {
                    predicates.add(likePredicate);
                }
            }
            if (category != null && !category.isBlank() && !"all".equalsIgnoreCase(category.trim())) {
                String trimmed = category.trim();
                try {
                    Integer catId = Integer.valueOf(trimmed);
                    predicates.add(cb.or(
                            cb.equal(catJoin.get("id"), catId),
                            cb.equal(catParentJoin.get("id"), catId),
                            cb.equal(subJoin.get("id"), catId),
                            cb.equal(subParentJoin.get("id"), catId)
                    ));
                } catch (NumberFormatException ignored) {
                    String low = trimmed.toLowerCase();
                    predicates.add(cb.or(
                            cb.equal(cb.lower(cb.coalesce(catJoin.get("name"), "")), low),
                            cb.equal(cb.lower(cb.coalesce(catParentJoin.get("name"), "")), low),
                            cb.equal(cb.lower(cb.coalesce(subJoin.get("name"), "")), low),
                            cb.equal(cb.lower(cb.coalesce(subParentJoin.get("name"), "")), low)
                    ));
                }
            }
            if (subcategory != null && !subcategory.isBlank() && !"all".equalsIgnoreCase(subcategory.trim())) {
                String subTrim = subcategory.trim();
                try {
                    Integer subId = Integer.valueOf(subTrim);
                    predicates.add(cb.or(
                            cb.equal(subJoin.get("id"), subId),
                            cb.and(cb.isNull(subJoin.get("id")), cb.equal(catJoin.get("id"), subId))
                    ));
                } catch (NumberFormatException ignored) {
                    String subLow = subTrim.toLowerCase();
                    predicates.add(cb.or(
                            cb.equal(cb.lower(cb.coalesce(subJoin.get("name"), "")), subLow),
                            cb.and(cb.isNull(subJoin.get("id")), cb.equal(cb.lower(cb.coalesce(catJoin.get("name"), "")), subLow))
                    ));
                }
            }
            if (brand != null && !brand.isBlank() && !"all".equalsIgnoreCase(brand.trim())) {
                predicates.add(cb.equal(cb.lower(cb.coalesce(root.get("brand"), "")), brand.trim().toLowerCase()));
            }
            if (Boolean.TRUE.equals(featured)) {
                predicates.add(cb.isTrue(root.get("featured")));
            }
            Expression<BigDecimal> effectivePriceExpr = cb.coalesce(root.get("discountPrice"), root.get("price"));
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(effectivePriceExpr, minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(effectivePriceExpr, maxPrice));
            }
            if (stock != null && !stock.isBlank()) {
                switch (stock.trim().toLowerCase()) {
                    case "in_stock" -> predicates.add(cb.greaterThan(root.get("availableQuantity"), 0.0));
                    case "low_stock" -> {
                        predicates.add(cb.greaterThan(root.get("availableQuantity"), 0.0));
                        predicates.add(cb.lessThanOrEqualTo(root.get("availableQuantity"), root.get("lowStockThreshold")));
                    }
                    case "out_of_stock" -> predicates.add(cb.lessThanOrEqualTo(root.get("availableQuantity"), 0.0));
                    default -> { }
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Specification<Product> buildSpec(
            String search,
            String category,
            String subcategory,
            String brand,
            Boolean featured,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String stock,
            boolean includeInactive
    ) {
        return buildSpec(search, List.of(), category, subcategory, brand, featured, minPrice, maxPrice, stock, includeInactive);
    }

    private List<Integer> resolveFullTextCandidateIds(String search) {
        if (search == null || search.isBlank()) {
            return List.of();
        }
        String sanitized = search.trim().replaceAll("[^\\p{Alnum}\\s\\-]", " ").replaceAll("\\s+", " ").trim();
        if (sanitized.isEmpty()) {
            return List.of();
        }
        try {
            List<Integer> ids = repository.searchFullTextIds(sanitized);
            return ids != null ? ids : List.of();
        } catch (Exception ex) {
            log.debug("Fallback to LIKE specification for search='{}': {}", sanitized, ex.getClass().getSimpleName());
            return List.of();
        }
    }

    private boolean shouldSortByFtsRelevance(String search, String sortBy, List<Integer> ftsIds) {
        if (search == null || search.isBlank() || ftsIds == null || ftsIds.isEmpty()) {
            return false;
        }
        return sortBy == null || sortBy.isBlank() || "relevance".equalsIgnoreCase(sortBy.trim());
    }

    private List<Product> sortByFtsRank(List<Product> products, List<Integer> rankedIds) {
        Map<Integer, Integer> rank = new HashMap<>(rankedIds.size());
        for (int i = 0; i < rankedIds.size(); i++) {
            rank.putIfAbsent(rankedIds.get(i), i);
        }
        return products.stream()
                .sorted(Comparator.comparingInt((Product p) -> rank.getOrDefault(p.getId(), Integer.MAX_VALUE))
                        .thenComparing(Product::getSalesCount, Comparator.reverseOrder())
                        .thenComparing(Product::getId))
                .toList();
    }

    private Sort parseSort(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        return switch (sortBy.trim().toLowerCase()) {
            case "price_asc", "price,asc" -> Sort.by(Sort.Direction.ASC, "price");
            case "price_desc", "price,desc" -> Sort.by(Sort.Direction.DESC, "price");
            case "name_asc", "name,asc" -> Sort.by(Sort.Direction.ASC, "name");
            case "name_desc", "name,desc" -> Sort.by(Sort.Direction.DESC, "name");
            case "stock_desc", "availablequantity,desc" -> Sort.by(Sort.Direction.DESC, "availableQuantity");
            case "stock_asc", "availablequantity,asc" -> Sort.by(Sort.Direction.ASC, "availableQuantity");
            case "newest", "createdat,desc" -> Sort.by(Sort.Direction.DESC, "createdAt");
            case "popular", "popularity", "sales_desc" -> Sort.by(Sort.Direction.DESC, "salesCount").and(Sort.by(Sort.Direction.ASC, "id"));
            case "featured" -> Sort.by(Sort.Direction.DESC, "featured").and(Sort.by(Sort.Direction.DESC, "salesCount")).and(Sort.by(Sort.Direction.ASC, "id"));
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
    }

    private ProductResponse enrichSingle(Product product) {
        Object[] stats = reviewRepository.summarizeRatingForProduct(product.getId());
        double avg = 0.0;
        long count = 0L;
        if (stats != null && stats.length > 0) {
            Object[] row = (stats[0] instanceof Object[] nested) ? nested : stats;
            if (row.length >= 2) {
                avg = row[0] instanceof Number n ? n.doubleValue() : 0.0;
                count = row[1] instanceof Number n ? n.longValue() : 0L;
            }
        }
        return mapper.toProductResponse(product, avg, count);
    }

    private List<ProductResponse> enrichList(List<Product> products) {
        if (products.isEmpty()) return List.of();
        List<Integer> ids = products.stream().map(Product::getId).toList();
        Map<Integer, double[]> ratingMap = new HashMap<>();
        for (Object[] row : reviewRepository.summarizeRatingsForProducts(ids)) {
            Integer pid = (Integer) row[0];
            double avg = row[1] instanceof Number n ? n.doubleValue() : 0.0;
            double cnt = row[2] instanceof Number n ? n.doubleValue() : 0.0;
            ratingMap.put(pid, new double[]{avg, cnt});
        }
        return products.stream().map(p -> {
            double[] stats = ratingMap.get(p.getId());
            if (stats == null) return mapper.toProductResponse(p, 0.0, 0L);
            return mapper.toProductResponse(p, stats[0], (long) stats[1]);
        }).toList();
    }
}
