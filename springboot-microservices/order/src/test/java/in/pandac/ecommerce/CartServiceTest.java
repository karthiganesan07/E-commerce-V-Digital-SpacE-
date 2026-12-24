package in.pandac.ecommerce;

import in.pandac.ecommerce.cart.CartDtos.AddCartItemRequest;
import in.pandac.ecommerce.cart.CartDtos.CartResponse;
import in.pandac.ecommerce.cart.CartDtos.MergeCartItemEntry;
import in.pandac.ecommerce.cart.CartDtos.MergeCartRequest;
import in.pandac.ecommerce.cart.CartDtos.UpdateCartItemRequest;
import in.pandac.ecommerce.cart.CartService;
import in.pandac.ecommerce.cart.ShoppingCart;
import in.pandac.ecommerce.cart.ShoppingCartItem;
import in.pandac.ecommerce.cart.ShoppingCartItemRepository;
import in.pandac.ecommerce.cart.ShoppingCartRepository;
import in.pandac.ecommerce.cart.ShoppingCartStatus;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private ShoppingCartRepository cartRepository;
    @Mock
    private ShoppingCartItemRepository itemRepository;
    @Mock
    private DownstreamOrderGateway downstreamGateway;

    private CartService cartService;
    private ShoppingCart activeCart;
    private List<ShoppingCartItem> dbItems;

    @BeforeEach
    void setUp() {
        cartService = new CartService(cartRepository, itemRepository, downstreamGateway);
        activeCart = ShoppingCart.builder()
                .id(100L)
                .customerId("cust-A")
                .status(ShoppingCartStatus.ACTIVE)
                .version(1L)
                .build();
        dbItems = new ArrayList<>();

        lenient().when(cartRepository.findByCustomerIdAndStatus("cust-A", ShoppingCartStatus.ACTIVE))
                .thenReturn(Optional.of(activeCart));
        lenient().when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(cartRepository.saveAndFlush(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(itemRepository.findAllByCartIdOrderByCreatedDateAscIdAsc(100L))
                .thenAnswer(inv -> new ArrayList<>(dbItems));
        lenient().when(itemRepository.findByCartIdAndProductId(any(), any()))
                .thenAnswer(inv -> {
                    Long cid = inv.getArgument(0);
                    Integer pid = inv.getArgument(1);
                    return dbItems.stream()
                            .filter(i -> i.getCart().getId().equals(cid) && i.getProductId().equals(pid))
                            .findFirst();
                });
        lenient().when(itemRepository.save(any(ShoppingCartItem.class)))
                .thenAnswer(inv -> {
                    ShoppingCartItem item = inv.getArgument(0);
                    if (item.getId() == null) item.setId((long) (dbItems.size() + 1));
                    if (!dbItems.contains(item)) dbItems.add(item);
                    return item;
                });
        lenient().doAnswer(inv -> {
            ShoppingCartItem item = inv.getArgument(0);
            dbItems.remove(item);
            return null;
        }).when(itemRepository).delete(any(ShoppingCartItem.class));
        lenient().doAnswer(inv -> {
            boolean saved = inv.getArgument(1);
            dbItems.removeIf(i -> i.isSavedForLater() == saved);
            return null;
        }).when(itemRepository).deleteAllByCartIdAndSavedForLater(any(), any(Boolean.class));
        lenient().doAnswer(inv -> {
            dbItems.clear();
            return null;
        }).when(itemRepository).deleteAllByCartId(any());
    }

    private ProductCatalogResponse product(int id, String name, String price, String discount, double qty, boolean active) {
        BigDecimal p = new BigDecimal(price);
        BigDecimal d = discount != null ? new BigDecimal(discount) : null;
        BigDecimal eff = d != null ? d : p;
        return new ProductCatalogResponse(id, "SKU-" + id, name, "desc", qty, p, 1, "Tech",
                "/images/test.jpg", active, "Acme", "Gadgets", d, eff, 5.0, null);
    }

    @Test
    void missingCustomerHeader_throwsUnauthorized() {
        assertThrows(UnauthorizedException.class, () -> cartService.getCart(null));
        assertThrows(UnauthorizedException.class, () -> cartService.getCart("   "));
    }

    @Test
    void createsCartForNewCustomerAndCalculatesServerTotals() {
        when(cartRepository.findByCustomerIdAndStatus("cust-NEW", ShoppingCartStatus.ACTIVE))
                .thenReturn(Optional.empty());
        ShoppingCart created = ShoppingCart.builder().id(200L).customerId("cust-NEW").status(ShoppingCartStatus.ACTIVE).version(0L).build();
        when(cartRepository.saveAndFlush(any(ShoppingCart.class))).thenReturn(created);
        when(itemRepository.findAllByCartIdOrderByCreatedDateAscIdAsc(200L)).thenReturn(List.of());

        CartResponse resp = cartService.getCart("cust-NEW");
        assertEquals(200L, resp.cartId());
        assertEquals("cust-NEW", resp.customerId());
        assertEquals(new BigDecimal("0.00"), resp.subtotal());
        assertEquals(new BigDecimal("999.00"), resp.freeShippingRemaining());
        assertFalse(resp.freeShippingUnlocked());
    }

    @Test
    void addDuplicateAndCalculateAuthoritativePriceSavingsAndGst() {
        when(downstreamGateway.findProductById(1))
                .thenReturn(product(1, "Keyboard", "1000.00", "700.00", 10, true));

        cartService.addItem("cust-A", new AddCartItemRequest(1, 1, new BigDecimal("700.00")));
        CartResponse resp = cartService.addItem("cust-A", new AddCartItemRequest(1, 1, new BigDecimal("650.00")));

        assertEquals(1, resp.items().size());
        assertEquals(2, resp.items().get(0).quantity());
        assertEquals(new BigDecimal("1400.00"), resp.subtotal());
        assertEquals(new BigDecimal("600.00"), resp.totalSavings());
        assertTrue(resp.freeShippingUnlocked());
        assertTrue(resp.notices().stream().anyMatch(n -> "PRICE_CHANGED".equals(n.code())));
        assertTrue(resp.items().get(0).priceChanged());
    }

    @Test
    void rejectsOutOfStockInactiveAndOverStockQuantities() {
        when(downstreamGateway.findProductById(2)).thenReturn(product(2, "OOS Mouse", "500.00", null, 0, true));
        when(downstreamGateway.findProductById(3)).thenReturn(product(3, "Retired Hub", "900.00", null, 10, false));
        when(downstreamGateway.findProductById(4)).thenReturn(product(4, "Limited SSD", "2500.00", null, 2, true));

        assertThrows(BusinessException.class, () -> cartService.addItem("cust-A", new AddCartItemRequest(2, 1, null)));
        assertThrows(BusinessException.class, () -> cartService.addItem("cust-A", new AddCartItemRequest(3, 1, null)));
        assertThrows(BusinessException.class, () -> cartService.addItem("cust-A", new AddCartItemRequest(4, 5, null)));
        assertThrows(BusinessException.class, () -> cartService.addItem("cust-A", new AddCartItemRequest(4, 0, null)));
    }

    @Test
    void getCartClampsQuantityWhenLiveStockDrops() {
        dbItems.add(ShoppingCartItem.builder().id(1L).cart(activeCart).productId(5).quantity(6).savedForLater(false).build());
        when(downstreamGateway.findProductById(5)).thenReturn(product(5, "Webcam", "1500.00", null, 2, true));

        CartResponse resp = cartService.getCart("cust-A");
        assertEquals(2, resp.items().get(0).quantity());
        assertTrue(resp.items().get(0).stockAdjusted());
        assertTrue(resp.notices().stream().anyMatch(n -> "STOCK_ADJUSTED".equals(n.code())));
    }

    @Test
    void updateZeroRemovesItemAndSaveMovePreserveShelf() {
        when(downstreamGateway.findProductById(1)).thenReturn(product(1, "Speaker", "1200.00", null, 5, true));
        cartService.addItem("cust-A", new AddCartItemRequest(1, 2, null));

        CartResponse saved = cartService.saveForLater("cust-A", 1);
        assertEquals(0, saved.items().size());
        assertEquals(1, saved.savedItems().size());

        // Clear active cart preserves saved-for-later items
        CartResponse afterClear = cartService.clearCart("cust-A", false);
        assertEquals(1, afterClear.savedItems().size());

        CartResponse moved = cartService.moveSavedToCart("cust-A", 1);
        assertEquals(1, moved.items().size());
        assertEquals(0, moved.savedItems().size());

        CartResponse removed = cartService.updateItemQuantity("cust-A", 1, new UpdateCartItemRequest(0, null));
        assertEquals(0, removed.items().size());
    }

    @Test
    void mergeGuestCartDeduplicatesClampsAndReportsSkippedItems() {
        dbItems.add(ShoppingCartItem.builder().id(1L).cart(activeCart).productId(1).quantity(2).savedForLater(false).build());
        when(downstreamGateway.findProductById(1)).thenReturn(product(1, "Cable", "500.00", null, 3, true));
        when(downstreamGateway.findProductById(2)).thenReturn(product(2, "Inactive Case", "400.00", null, 5, false));
        when(downstreamGateway.findProductById(3)).thenReturn(product(3, "OOS Watch", "2999.00", null, 0, true));
        when(downstreamGateway.findProductById(99)).thenThrow(new EntityNotFoundException("missing"));
        when(downstreamGateway.findProductById(4)).thenReturn(product(4, "Stand", "799.00", null, 10, true));

        MergeCartRequest req = new MergeCartRequest(
                List.of(
                        new MergeCartItemEntry(1, 2, new BigDecimal("450.00")),
                        new MergeCartItemEntry(1, 1, null),
                        new MergeCartItemEntry(2, 1, null),
                        new MergeCartItemEntry(3, 1, null),
                        new MergeCartItemEntry(99, 1, null)
                ),
                List.of(
                        new MergeCartItemEntry(1, 1, null), // already active -> skip dup
                        new MergeCartItemEntry(4, 1, null)
                )
        );

        CartResponse resp = cartService.mergeGuestCart("cust-A", req);
        assertEquals(1, resp.items().size());
        assertEquals(3, resp.items().get(0).quantity()); // clamped to stock=3
        assertEquals(1, resp.savedItems().size());
        assertEquals(4, resp.savedItems().get(0).productId());
        assertTrue(resp.notices().stream().anyMatch(n -> "STOCK_ADJUSTED".equals(n.code())));
        assertTrue(resp.notices().stream().anyMatch(n -> "PRICE_CHANGED".equals(n.code())));
        assertTrue(resp.notices().stream().anyMatch(n -> "OUT_OF_STOCK".equals(n.code())));
        assertTrue(resp.notices().stream().anyMatch(n -> "UNAVAILABLE_REMOVED".equals(n.code())));
        verify(itemRepository, times(2)).save(any(ShoppingCartItem.class));
    }

    @Test
    void clearWithIncludeSavedRemovesEverything() {
        dbItems.add(ShoppingCartItem.builder().id(1L).cart(activeCart).productId(1).quantity(1).savedForLater(false).build());
        dbItems.add(ShoppingCartItem.builder().id(2L).cart(activeCart).productId(2).quantity(1).savedForLater(true).build());

        CartResponse resp = cartService.clearCart("cust-A", true);
        assertEquals(0, resp.items().size());
        assertEquals(0, resp.savedItems().size());
    }

    @Test
    void concurrentActiveCartCreationUsesConflictSafeUpsertWithoutSessionFlushCrash() {
        ShoppingCart raceWinner = ShoppingCart.builder()
                .id(202L)
                .customerId("cust-race")
                .status(ShoppingCartStatus.ACTIVE)
                .version(0L)
                .build();
        when(cartRepository.findByCustomerIdAndStatus("cust-race", ShoppingCartStatus.ACTIVE))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(raceWinner));
        when(cartRepository.insertActiveCartIfAbsent("cust-race")).thenReturn(0);
        when(itemRepository.findAllByCartIdOrderByCreatedDateAscIdAsc(202L)).thenReturn(List.of());

        CartResponse resp = cartService.getCart("cust-race");
        assertEquals(202L, resp.cartId());
        verify(cartRepository).insertActiveCartIfAbsent("cust-race");
        verify(cartRepository, times(0)).saveAndFlush(any(ShoppingCart.class));
    }
}
