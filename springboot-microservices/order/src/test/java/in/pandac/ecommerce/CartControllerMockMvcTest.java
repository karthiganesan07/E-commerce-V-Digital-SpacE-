package in.pandac.ecommerce;

import in.pandac.ecommerce.cart.CartController;
import in.pandac.ecommerce.cart.CartDtos.CartResponse;
import in.pandac.ecommerce.cart.CartService;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CartControllerMockMvcTest {

    private MockMvc mockMvc;

    @Mock
    private CartService cartService;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CartController(cartService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private CartResponse emptyCart(String customerId) {
        return new CartResponse(1L, customerId, "ACTIVE", 0L, List.of(), List.of(), List.of(),
                0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("999.00"), new BigDecimal("999.00"), false, LocalDateTime.now());
    }

    @Test
    void getCartWithoutAuthHeader_returns401() throws Exception {
        when(cartService.getCart(null)).thenThrow(new UnauthorizedException("Authentication required."));
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void addItemWithZeroQuantity_returns400ValidationError() throws Exception {
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("X-User-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists());
    }

    @Test
    void concurrentUpdateConflict_returns409() throws Exception {
        when(cartService.updateItemQuantity(eq("cust-1"), eq(1), any()))
                .thenThrow(new OptimisticLockingFailureException("version mismatch"));
        mockMvc.perform(put("/api/v1/cart/items/1")
                        .header("X-User-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void cartLifecycleEndpointsReturn200() throws Exception {
        when(cartService.getCart("cust-1")).thenReturn(emptyCart("cust-1"));
        when(cartService.addItem(eq("cust-1"), any())).thenReturn(emptyCart("cust-1"));
        when(cartService.saveForLater("cust-1", 1)).thenReturn(emptyCart("cust-1"));
        when(cartService.moveSavedToCart("cust-1", 1)).thenReturn(emptyCart("cust-1"));
        when(cartService.removeItem("cust-1", 1)).thenReturn(emptyCart("cust-1"));
        when(cartService.clearCart("cust-1", false)).thenReturn(emptyCart("cust-1"));
        when(cartService.mergeGuestCart(eq("cust-1"), any())).thenReturn(emptyCart("cust-1"));

        mockMvc.perform(get("/api/v1/cart").header("X-User-Id", "cust-1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/cart/items").header("X-User-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"productId\":1,\"quantity\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/cart/items/1/save-for-later").header("X-User-Id", "cust-1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/cart/items/1/move-to-cart").header("X-User-Id", "cust-1")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/cart/items/1").header("X-User-Id", "cust-1")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/cart").header("X-User-Id", "cust-1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/cart/merge").header("X-User-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[{\"productId\":1,\"quantity\":2}],\"savedItems\":[]}"))
                .andExpect(status().isOk());
    }
}
