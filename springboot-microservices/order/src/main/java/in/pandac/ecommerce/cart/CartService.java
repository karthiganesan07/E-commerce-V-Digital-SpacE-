package in.pandac.ecommerce.cart;

import in.pandac.ecommerce.cart.CartDtos.AddCartItemRequest;
import in.pandac.ecommerce.cart.CartDtos.CartItemResponse;
import in.pandac.ecommerce.cart.CartDtos.CartNotice;
import in.pandac.ecommerce.cart.CartDtos.CartResponse;
import in.pandac.ecommerce.cart.CartDtos.MergeCartItemEntry;
import in.pandac.ecommerce.cart.CartDtos.MergeCartRequest;
import in.pandac.ecommerce.cart.CartDtos.UpdateCartItemRequest;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.DownstreamUnavailableException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteItemRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteLineResponse;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteResponse;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartService {

    public static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("999.00");
    private static final BigDecimal GST_DIVISOR = new BigDecimal("1.18");
    private static final int MAX_QTY_PER_ITEM = 999;

    private final ShoppingCartRepository cartRepository;
    private final ShoppingCartItemRepository itemRepository;
    private final DownstreamOrderGateway downstreamGateway;

    @Transactional
    public CartResponse getCart(String requesterId) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        return buildCartResponse(cart, List.of(), Map.of());
    }

    @Transactional
    public CartResponse addItem(String requesterId, AddCartItemRequest request) {
        String customerId = requireCustomerId(requesterId);
        if (request == null || request.productId() == null) {
            throw new BusinessException("Product ID is required.");
        }
        int addQty = validatePositiveQuantity(request.quantity());
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        ProductCatalogResponse product = fetchActiveInStockProduct(request.productId());
        int stock = Math.max(0, (int) Math.floor(product.availableQuantity()));

        List<CartNotice> notices = new ArrayList<>();
        Map<Integer, BigDecimal> previousPrices = new LinkedHashMap<>();
        recordPriceChangeIfNeeded(product, request.expectedUnitPrice(), notices, previousPrices);

        Optional<ShoppingCartItem> existingOpt = itemRepository.findByCartIdAndProductId(cart.getId(), request.productId());
        if (existingOpt.isPresent()) {
            ShoppingCartItem item = existingOpt.get();
            if (item.isSavedForLater()) {
                item.setSavedForLater(false);
                int clamped = Math.min(addQty, stock);
                if (clamped < addQty) {
                    notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                            "Quantity adjusted to " + clamped + " (max available stock)."));
                }
                item.setQuantity(clamped);
            } else {
                long desired = (long) item.getQuantity() + addQty;
                if (desired > stock) {
                    if (item.getQuantity() >= stock) {
                        throw new BusinessException("Maximum available stock (" + stock + ") is already in your cart for " + product.name() + ".");
                    }
                    item.setQuantity(stock);
                    notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                            "Adjusted quantity for " + product.name() + " to available stock (" + stock + ")."));
                } else {
                    item.setQuantity((int) Math.min(MAX_QTY_PER_ITEM, desired));
                }
            }
            itemRepository.save(item);
        } else {
            if (addQty > stock) {
                throw new BusinessException("Only " + stock + " unit(s) available for " + product.name() + ".");
            }
            ShoppingCartItem created = ShoppingCartItem.builder()
                    .cart(cart)
                    .productId(product.id())
                    .quantity(addQty)
                    .savedForLater(false)
                    .build();
            itemRepository.save(created);
        }

        touchCart(cart);
        return buildCartResponse(cart, notices, previousPrices);
    }

    @Transactional
    public CartResponse updateItemQuantity(String requesterId, Integer productId, UpdateCartItemRequest request) {
        String customerId = requireCustomerId(requesterId);
        if (productId == null) {
            throw new BusinessException("Product ID is required.");
        }
        if (request == null || request.quantity() == null || request.quantity() < 0 || request.quantity() > MAX_QTY_PER_ITEM) {
            throw new BusinessException("Quantity must be between 0 and " + MAX_QTY_PER_ITEM + ".");
        }
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        ShoppingCartItem item = itemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> new EntityNotFoundException("Item is not in your cart: product #" + productId));

        if (request.quantity() == 0) {
            itemRepository.delete(item);
            touchCart(cart);
            return buildCartResponse(cart, List.of(), Map.of());
        }

        ProductCatalogResponse product = fetchActiveInStockProduct(productId);
        int stock = Math.max(0, (int) Math.floor(product.availableQuantity()));
        if (request.quantity() > stock) {
            throw new BusinessException("Only " + stock + " unit(s) available for " + product.name() + ".");
        }

        List<CartNotice> notices = new ArrayList<>();
        Map<Integer, BigDecimal> previousPrices = new LinkedHashMap<>();
        recordPriceChangeIfNeeded(product, request.expectedUnitPrice(), notices, previousPrices);

        item.setQuantity(request.quantity());
        itemRepository.save(item);
        touchCart(cart);
        return buildCartResponse(cart, notices, previousPrices);
    }

    @Transactional
    public CartResponse removeItem(String requesterId, Integer productId) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        itemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .ifPresent(itemRepository::delete);
        touchCart(cart);
        return buildCartResponse(cart, List.of(), Map.of());
    }

    @Transactional
    public CartResponse clearCart(String requesterId, boolean includeSaved) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        if (includeSaved) {
            itemRepository.deleteAllByCartId(cart.getId());
        } else {
            itemRepository.deleteAllByCartIdAndSavedForLater(cart.getId(), false);
        }
        touchCart(cart);
        return buildCartResponse(cart, List.of(), Map.of());
    }

    @Transactional
    public CartResponse saveForLater(String requesterId, Integer productId) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        Optional<ShoppingCartItem> existingOpt = itemRepository.findByCartIdAndProductId(cart.getId(), productId);
        if (existingOpt.isPresent()) {
            ShoppingCartItem item = existingOpt.get();
            item.setSavedForLater(true);
            itemRepository.save(item);
        } else {
            // Allow saving a valid active product directly even if not yet in active cart
            ProductCatalogResponse product = fetchActiveProductAllowZeroStock(productId);
            itemRepository.save(ShoppingCartItem.builder()
                    .cart(cart)
                    .productId(product.id())
                    .quantity(1)
                    .savedForLater(true)
                    .build());
        }
        touchCart(cart);
        return buildCartResponse(cart, List.of(), Map.of());
    }

    @Transactional
    public CartResponse moveSavedToCart(String requesterId, Integer productId) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        ShoppingCartItem item = itemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> new EntityNotFoundException("Saved item not found: product #" + productId));

        ProductCatalogResponse product = fetchActiveInStockProduct(productId);
        int stock = Math.max(0, (int) Math.floor(product.availableQuantity()));
        List<CartNotice> notices = new ArrayList<>();
        int targetQty = Math.min(Math.max(1, item.getQuantity()), stock);
        if (targetQty < item.getQuantity()) {
            notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                    "Quantity for " + product.name() + " adjusted to available stock (" + stock + ")."));
        }
        item.setQuantity(targetQty);
        item.setSavedForLater(false);
        itemRepository.save(item);
        touchCart(cart);
        return buildCartResponse(cart, notices, Map.of());
    }

    @Transactional
    public CartResponse mergeGuestCart(String requesterId, MergeCartRequest request) {
        String customerId = requireCustomerId(requesterId);
        ShoppingCart cart = getOrCreateActiveCart(customerId);
        List<CartNotice> notices = new ArrayList<>();
        Map<Integer, BigDecimal> previousPrices = new LinkedHashMap<>();

        List<MergeCartItemEntry> activeEntries = request != null && request.items() != null
                ? request.items() : List.of();
        List<MergeCartItemEntry> savedEntries = request != null && request.savedItems() != null
                ? request.savedItems() : List.of();

        // Deduplicate active guest entries by summing quantities
        Map<Integer, Integer> mergedQtyByProduct = new LinkedHashMap<>();
        Map<Integer, BigDecimal> expectedPriceByProduct = new LinkedHashMap<>();
        for (MergeCartItemEntry entry : activeEntries) {
            if (entry == null || entry.productId() == null) continue;
            int qty = entry.quantity() != null ? entry.quantity() : 1;
            if (qty <= 0) continue;
            mergedQtyByProduct.merge(entry.productId(), qty, (a, b) -> Math.min(MAX_QTY_PER_ITEM, a + b));
            if (entry.expectedUnitPrice() != null) {
                expectedPriceByProduct.put(entry.productId(), entry.expectedUnitPrice());
            }
        }

        for (Map.Entry<Integer, Integer> e : mergedQtyByProduct.entrySet()) {
            Integer productId = e.getKey();
            int guestQty = e.getValue();
            ProductCatalogResponse product = fetchProductOrNull(productId);
            if (product == null || !product.active()) {
                notices.add(new CartNotice("UNAVAILABLE_REMOVED", productId,
                        product != null ? product.name() : ("Product #" + productId),
                        "Skipped unavailable or inactive product #" + productId + " during cart merge."));
                continue;
            }
            recordPriceChangeIfNeeded(product, expectedPriceByProduct.get(productId), notices, previousPrices);
            int stock = Math.max(0, (int) Math.floor(product.availableQuantity()));
            if (stock <= 0) {
                notices.add(new CartNotice("OUT_OF_STOCK", product.id(), product.name(),
                        product.name() + " is currently out of stock and was kept out of active cart."));
                continue;
            }

            Optional<ShoppingCartItem> existingOpt = itemRepository.findByCartIdAndProductId(cart.getId(), productId);
            if (existingOpt.isPresent()) {
                ShoppingCartItem item = existingOpt.get();
                int baseQty = item.isSavedForLater() ? 0 : item.getQuantity();
                int combined = Math.min(MAX_QTY_PER_ITEM, baseQty + guestQty);
                int clamped = Math.min(combined, stock);
                if (clamped < combined) {
                    notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                            "Adjusted merged quantity for " + product.name() + " to available stock (" + stock + ")."));
                }
                item.setQuantity(clamped);
                item.setSavedForLater(false);
                itemRepository.save(item);
            } else {
                int clamped = Math.min(guestQty, stock);
                if (clamped < guestQty) {
                    notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                            "Adjusted quantity for " + product.name() + " to available stock (" + stock + ")."));
                }
                itemRepository.save(ShoppingCartItem.builder()
                        .cart(cart)
                        .productId(productId)
                        .quantity(clamped)
                        .savedForLater(false)
                        .build());
            }
        }

        // Merge saved-for-later entries only if not already in active cart
        for (MergeCartItemEntry entry : savedEntries) {
            if (entry == null || entry.productId() == null) continue;
            if (itemRepository.findByCartIdAndProductId(cart.getId(), entry.productId()).isPresent()) {
                continue;
            }
            ProductCatalogResponse product = fetchProductOrNull(entry.productId());
            if (product == null || !product.active()) {
                notices.add(new CartNotice("UNAVAILABLE_REMOVED", entry.productId(),
                        product != null ? product.name() : ("Product #" + entry.productId()),
                        "Skipped unavailable saved item #" + entry.productId() + " during merge."));
                continue;
            }
            itemRepository.save(ShoppingCartItem.builder()
                    .cart(cart)
                    .productId(entry.productId())
                    .quantity(1)
                    .savedForLater(true)
                    .build());
        }

        touchCart(cart);
        return buildCartResponse(cart, notices, previousPrices);
    }

    private CartResponse buildCartResponse(
            ShoppingCart cart,
            List<CartNotice> initialNotices,
            Map<Integer, BigDecimal> previousPrices
    ) {
        List<ShoppingCartItem> rows = itemRepository.findAllByCartIdOrderByCreatedDateAscIdAsc(cart.getId());
        List<CartItemResponse> activeItems = new ArrayList<>();
        List<CartItemResponse> savedItems = new ArrayList<>();
        List<CartNotice> notices = new ArrayList<>(initialNotices);

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalSavings = BigDecimal.ZERO;
        BigDecimal bulkDiscountTotal = BigDecimal.ZERO;
        int itemCount = 0;

        List<ShoppingCartItem> activeRows = rows.stream().filter(r -> !r.isSavedForLater()).toList();
        List<BulkQuoteItemRequest> bulkReqItems = activeRows.stream()
                .filter(r -> r.getProductId() != null && r.getQuantity() >= 2)
                .map(r -> new BulkQuoteItemRequest(r.getProductId(), r.getQuantity()))
                .toList();
        Map<Integer, BulkQuoteLineResponse> bulkByProductId = new java.util.LinkedHashMap<>();
        if (!bulkReqItems.isEmpty()) {
            try {
                BulkQuoteResponse bq = downstreamGateway.quoteBulkPricing(bulkReqItems);
                if (bq != null && bq.lines() != null) {
                    for (BulkQuoteLineResponse bl : bq.lines()) {
                        if (bl.productId() != null) {
                            bulkByProductId.put(bl.productId(), bl);
                        }
                    }
                }
            } catch (Exception ex) {
                log.debug("Bulk pricing quote skipped in cart preview: {}", ex.getMessage());
            }
        }

        for (ShoppingCartItem row : rows) {
            ProductCatalogResponse product = fetchProductOrNull(row.getProductId());
            if (product == null) {
                notices.add(new CartNotice("UNAVAILABLE", row.getProductId(), "Product #" + row.getProductId(),
                        "Product #" + row.getProductId() + " is no longer available in the catalog."));
                CartItemResponse missing = new CartItemResponse(
                        row.getProductId(), null, "Unavailable Product #" + row.getProductId(),
                        null, null, null, null, row.getQuantity(),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, BigDecimal.ZERO,
                        0, 10.0, false, false, false, false, null, row.isSavedForLater()
                );
                if (row.isSavedForLater()) savedItems.add(missing); else activeItems.add(missing);
                continue;
            }

            BigDecimal listPrice = (product.price() != null ? product.price() : BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal effective = product.resolvedEffectivePrice().setScale(2, RoundingMode.HALF_UP);
            int stock = Math.max(0, (int) Math.floor(product.availableQuantity()));
            boolean inStock = product.active() && stock > 0;
            boolean stockAdjusted = false;
            int qty = row.getQuantity();

            if (!row.isSavedForLater() && product.active() && stock > 0 && qty > stock) {
                qty = stock;
                row.setQuantity(stock);
                itemRepository.save(row);
                stockAdjusted = true;
                notices.add(new CartNotice("STOCK_ADJUSTED", product.id(), product.name(),
                        "Quantity for " + product.name() + " was adjusted to available stock (" + stock + ")."));
            } else if (!row.isSavedForLater() && (!product.active() || stock <= 0)) {
                notices.add(new CartNotice(
                        !product.active() ? "INACTIVE" : "OUT_OF_STOCK",
                        product.id(),
                        product.name(),
                        !product.active()
                                ? product.name() + " is currently inactive and cannot be checked out."
                                : product.name() + " is currently out of stock."
                ));
            }

            BigDecimal prevPrice = previousPrices.get(product.id());
            boolean priceChanged = prevPrice != null && prevPrice.setScale(2, RoundingMode.HALF_UP).compareTo(effective) != 0;
            BulkQuoteLineResponse bulkLine = !row.isSavedForLater() ? bulkByProductId.get(product.id()) : null;
            BigDecimal bulkUnitPrice = (bulkLine != null && bulkLine.bulkUnitPrice() != null)
                    ? bulkLine.bulkUnitPrice().setScale(2, RoundingMode.HALF_UP)
                    : effective;
            BigDecimal lineBulkSavings = (!row.isSavedForLater() && inStock && bulkUnitPrice.compareTo(effective) < 0)
                    ? effective.subtract(bulkUnitPrice).multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            String bulkRuleName = lineBulkSavings.compareTo(BigDecimal.ZERO) > 0 && bulkLine != null
                    ? bulkLine.appliedRuleName()
                    : null;
            BigDecimal lineTotal = bulkUnitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);

            CartItemResponse itemResp = new CartItemResponse(
                    product.id(),
                    product.sku(),
                    product.name(),
                    product.brand(),
                    product.categoryName(),
                    product.subcategoryName(),
                    product.imageUrl(),
                    qty,
                    listPrice,
                    product.discountPrice() != null ? product.discountPrice().setScale(2, RoundingMode.HALF_UP) : null,
                    effective,
                    lineTotal,
                    product.availableQuantity(),
                    product.resolvedLowStockThreshold(),
                    product.active(),
                    inStock,
                    stockAdjusted,
                    priceChanged,
                    prevPrice != null ? prevPrice.setScale(2, RoundingMode.HALF_UP) : null,
                    row.isSavedForLater(),
                    bulkUnitPrice,
                    lineBulkSavings,
                    bulkRuleName
            );

            if (row.isSavedForLater()) {
                savedItems.add(itemResp);
            } else {
                activeItems.add(itemResp);
                if (inStock) {
                    itemCount += qty;
                    subtotal = subtotal.add(lineTotal);
                    if (listPrice.compareTo(effective) > 0) {
                        totalSavings = totalSavings.add(listPrice.subtract(effective).multiply(BigDecimal.valueOf(qty)));
                    }
                    if (lineBulkSavings.compareTo(BigDecimal.ZERO) > 0) {
                        bulkDiscountTotal = bulkDiscountTotal.add(lineBulkSavings);
                        totalSavings = totalSavings.add(lineBulkSavings);
                    }
                }
            }
        }

        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        totalSavings = totalSavings.setScale(2, RoundingMode.HALF_UP);
        bulkDiscountTotal = bulkDiscountTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal baseExGst = subtotal.divide(GST_DIVISOR, 2, RoundingMode.HALF_UP);
        BigDecimal estimatedGst = subtotal.subtract(baseExGst).setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = FREE_SHIPPING_THRESHOLD.subtract(subtotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean freeUnlocked = subtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0;

        return new CartResponse(
                cart.getId(),
                cart.getCustomerId(),
                cart.getStatus().name(),
                cart.getVersion(),
                activeItems,
                savedItems,
                notices,
                itemCount,
                subtotal,
                totalSavings,
                estimatedGst,
                FREE_SHIPPING_THRESHOLD,
                remaining,
                freeUnlocked,
                cart.getLastModifiedDate() != null ? cart.getLastModifiedDate() : cart.getCreatedDate(),
                bulkDiscountTotal
        );
    }

    private ShoppingCart getOrCreateActiveCart(String customerId) {
        Optional<ShoppingCart> existing = cartRepository.findByCustomerIdAndStatus(customerId, ShoppingCartStatus.ACTIVE);
        if (existing.isPresent()) {
            return existing.get();
        }
        cartRepository.insertActiveCartIfAbsent(customerId);
        return cartRepository.findByCustomerIdAndStatus(customerId, ShoppingCartStatus.ACTIVE)
                .orElseGet(() -> cartRepository.saveAndFlush(ShoppingCart.builder()
                        .customerId(customerId)
                        .status(ShoppingCartStatus.ACTIVE)
                        .build()));
    }

    private void touchCart(ShoppingCart cart) {
        cart.setLastModifiedDate(LocalDateTime.now());
        cartRepository.save(cart);
    }

    private void recordPriceChangeIfNeeded(
            ProductCatalogResponse product,
            BigDecimal expectedUnitPrice,
            List<CartNotice> notices,
            Map<Integer, BigDecimal> previousPrices
    ) {
        if (expectedUnitPrice == null) return;
        BigDecimal expected = expectedUnitPrice.setScale(2, RoundingMode.HALF_UP);
        BigDecimal current = product.resolvedEffectivePrice().setScale(2, RoundingMode.HALF_UP);
        if (expected.compareTo(current) != 0) {
            previousPrices.put(product.id(), expected);
            notices.add(new CartNotice("PRICE_CHANGED", product.id(), product.name(),
                    "Price for " + product.name() + " updated from Rs." + expected + " to Rs." + current + "."));
        }
    }

    private ProductCatalogResponse fetchActiveInStockProduct(Integer productId) {
        ProductCatalogResponse product = fetchActiveProductAllowZeroStock(productId);
        if (Math.floor(product.availableQuantity()) <= 0) {
            throw new BusinessException(product.name() + " is currently out of stock.");
        }
        return product;
    }

    private ProductCatalogResponse fetchActiveProductAllowZeroStock(Integer productId) {
        ProductCatalogResponse product = downstreamGateway.findProductById(productId);
        if (product == null) {
            throw new EntityNotFoundException("Product not found with ID: " + productId);
        }
        if (!product.active()) {
            throw new BusinessException(product.name() + " is currently unavailable.");
        }
        return product;
    }

    private ProductCatalogResponse fetchProductOrNull(Integer productId) {
        try {
            return downstreamGateway.findProductById(productId);
        } catch (EntityNotFoundException ex) {
            return null;
        } catch (DownstreamUnavailableException ex) {
            log.warn("Product service unavailable while hydrating cart item productId={}: {}", productId, ex.getMessage());
            throw ex;
        }
    }

    private int validatePositiveQuantity(Integer qty) {
        if (qty == null || qty < 1 || qty > MAX_QTY_PER_ITEM) {
            throw new BusinessException("Quantity must be between 1 and " + MAX_QTY_PER_ITEM + ".");
        }
        return qty;
    }

    private String requireCustomerId(String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new UnauthorizedException("Authentication required to access your shopping cart.");
        }
        return requesterId.trim();
    }
}
