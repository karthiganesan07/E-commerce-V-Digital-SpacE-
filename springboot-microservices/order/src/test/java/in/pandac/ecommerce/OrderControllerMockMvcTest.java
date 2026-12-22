package in.pandac.ecommerce;

import in.pandac.ecommerce.admin.AdminAuditPublisher;
import in.pandac.ecommerce.exception.PaymentDeclinedException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.order.OrderController;
import in.pandac.ecommerce.order.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OrderControllerMockMvcTest {

    private MockMvc mockMvc;

    @Mock
    private OrderService orderService;
    @Mock
    private AdminAuditPublisher auditPublisher;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(orderService, auditPublisher))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void findMyOrdersWithoutUserHeader_returns401Json() throws Exception {
        when(orderService.findMyOrders(null))
                .thenThrow(new UnauthorizedException("Authentication required."));

        mockMvc.perform(get("/api/v1/orders/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void updateStatusWithMissingTarget_returns400WithFieldError() throws Exception {
        mockMvc.perform(patch("/api/v1/orders/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"missing status\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.status").exists());
    }

    @Test
    void declinedPaymentDuringCheckout_returns402PaymentRequired() throws Exception {
        when(orderService.createOrder(any(), any(), any(), any()))
                .thenThrow(new PaymentDeclinedException("Payment was declined and product stock was restored."));

        mockMvc.perform(post("/api/v1/orders")
                        .header("X-User-Id", "cust-1")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reference": "REF-DECLINE-1",
                                  "amount": 100.00,
                                  "paymentMethod": "CREDIT_CARD",
                                  "customerId": "cust-1",
                                  "products": [{"productId": 1, "quantity": 1}],
                                  "simulateFailure": true
                                }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402));
    }
}
