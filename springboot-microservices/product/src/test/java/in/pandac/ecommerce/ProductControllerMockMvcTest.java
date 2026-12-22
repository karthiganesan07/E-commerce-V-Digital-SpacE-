package in.pandac.ecommerce;

import in.pandac.ecommerce.config.CorrelationIdFilter;
import in.pandac.ecommerce.coupon.CouponController;
import in.pandac.ecommerce.coupon.CouponService;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.product.ProductController;
import in.pandac.ecommerce.product.ProductService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProductControllerMockMvcTest {

    private MockMvc mockMvc;

    @Mock
    private ProductService productService;
    @Mock
    private CouponService couponService;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ProductController(productService),
                        new CouponController(couponService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void missingProduct_returnsHttp404JsonAndEchoesCorrelationId() throws Exception {
        when(productService.findById(99999))
                .thenThrow(new EntityNotFoundException("Product not found with ID:: 99999"));

        mockMvc.perform(get("/api/v1/products/99999")
                        .header("X-Correlation-Id", "m8-prod-corr-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-Id", "m8-prod-corr-404"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.correlationId").value("m8-prod-corr-404"))
                .andExpect(jsonPath("$.path").value("/api/v1/products/99999"));
    }

    @Test
    void invalidCouponValidateBody_returns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/coupons/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"\",\"subtotal\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.code").exists())
                .andExpect(jsonPath("$.fieldErrors.subtotal").exists());
    }
}
