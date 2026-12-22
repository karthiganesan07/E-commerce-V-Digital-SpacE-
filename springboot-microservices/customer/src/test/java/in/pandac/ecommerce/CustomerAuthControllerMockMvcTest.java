package in.pandac.ecommerce;

import in.pandac.ecommerce.audit.AuditLogService;
import in.pandac.ecommerce.auth.AuthController;
import in.pandac.ecommerce.auth.AuthDtos.AuthResponse;
import in.pandac.ecommerce.auth.AuthDtos.AuthSession;
import in.pandac.ecommerce.auth.AuthService;
import in.pandac.ecommerce.customer.CustomerController;
import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.customer.CustomerService;
import in.pandac.ecommerce.customer.Role;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CustomerAuthControllerMockMvcTest {

    private MockMvc mockMvc;

    @Mock
    private AuthService authService;
    @Mock
    private CustomerService customerService;
    @Mock
    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(authService),
                        new CustomerController(customerService, auditLogService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registerWithInvalidEmailAndShortPassword_returns400FieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstname": "Ada",
                                  "lastname": "Lovelace",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void validLogin_setsHttpOnlyRefreshCookieAndReturnsAccessToken() throws Exception {
        var user = new CustomerResponse("c-1", "Ada", "Lovelace", "ada@example.com", null, Role.CUSTOMER);
        var session = new AuthSession(new AuthResponse("jwt.access.token", "Bearer", 900, user), "raw-refresh-1");
        when(authService.login(any())).thenReturn(session);
        when(authService.buildRefreshCookie("raw-refresh-1"))
                .thenReturn(ResponseCookie.from(AuthService.REFRESH_COOKIE_NAME, "raw-refresh-1")
                        .httpOnly(true).path("/api/v1/auth").sameSite("Lax").build());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString(AuthService.REFRESH_COOKIE_NAME)))
                .andExpect(jsonPath("$.accessToken").value("jwt.access.token"))
                .andExpect(jsonPath("$.user.email").value("ada@example.com"));
    }

    @Test
    void getMeWithoutUserIdHeader_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/customers/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
