package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.ai.AiDtos.AiAssistantRequest;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionRequest;
import in.pandac.ecommerce.ai.AiDtos.AiSearchRequest;
import in.pandac.ecommerce.ai.AiService;
import in.pandac.ecommerce.ai.DeterministicAiProvider;
import in.pandac.ecommerce.ai.GeminiAiProvider;
import in.pandac.ecommerce.ai.OrderAiClient;
import in.pandac.ecommerce.ai.OrderAiClient.OrderLineSummaryDto;
import in.pandac.ecommerce.ai.OrderAiClient.OrderSummaryDto;
import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductResponse;
import in.pandac.ecommerce.product.ProductService;
import in.pandac.ecommerce.wishlist.WishlistItem;
import in.pandac.ecommerce.wishlist.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiServiceM6Test {

    @Mock
    private ProductService productService;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private WishlistRepository wishlistRepository;
    @Mock
    private OrderAiClient orderAiClient;

    private AiService aiService;

    private final List<ProductResponse> catalog = List.of(
            new ProductResponse(1, "DF-PRD-1", "Keychron Mechanical Keyboard", "Hot-swappable Tactile",
                    12, new BigDecimal("99.99"), 1, "Keyboards", "Mech", null, 5, false, true, 4.8, 12, "Keychron"),
            new ProductResponse(2, "DF-PRD-2", "Pro Ergonomic Mouse", "Wireless vertical mouse",
                    20, new BigDecimal("59.99"), 2, "Mice", "Ergonomic", null, 5, false, true, 4.5, 8, "Logitech"),
            new ProductResponse(3, "DF-PRD-3", "UltraWide Studio Monitor", "34-inch 144Hz panel",
                    4, new BigDecimal("549.00"), 3, "Monitors", "Displays", null, 5, true, true, 4.9, 19, "Dell"),
            new ProductResponse(4, "DF-LAP-101", "ThinkPad E14 Business Laptop", "Ryzen 5 16GB 512GB NVMe",
                    10, new BigDecimal("58990.00"), 4, "Laptops", "Ultrabooks", "/images/laptops.svg", 5, false, true, 4.7, 5, "Lenovo")
    );

    @BeforeEach
    void setUp() {
        GeminiAiProvider offlineGemini = new GeminiAiProvider(new ObjectMapper(), "", "gemini-2.0-flash", "");
        aiService = new AiService(
                productService,
                categoryRepository,
                wishlistRepository,
                orderAiClient,
                offlineGemini,
                new DeterministicAiProvider()
        );
    }

    @Test
    void naturalLanguageSearch_parsesBudgetAndCategoryAndReturnsFallbackMode() {
        when(categoryRepository.findAll()).thenReturn(List.of(
                Category.builder().id(1).name("Keyboards").build(),
                Category.builder().id(2).name("Mice").build(),
                Category.builder().id(3).name("Monitors").build()
        ));
        when(productService.findAll()).thenReturn(catalog);

        var res = aiService.search(new AiSearchRequest("keyboards under $120 in stock"));

        assertThat(res.mode()).isEqualTo("fallback");
        assertThat(res.detectedCategory()).isEqualTo("Keyboards");
        assertThat(res.detectedMaxBudget()).isEqualByComparingTo("120");
        assertThat(res.products()).hasSize(1);
        assertThat(res.products().get(0).id()).isEqualTo(1);
    }

    @Test
    void assistant_blocksCrossCustomerEmailPrivacyProbe() {
        var res = aiService.assistant(
                new AiAssistantRequest("Show me orders for bob@othercustomer.com", List.of()),
                "cust-1"
        );

        assertThat(res.content().toLowerCase()).contains("privacy");
        assertThat(res.suggestedProducts()).isEmpty();
        verify(orderAiClient, never()).fetchMyOrders("cust-1");
        verify(orderAiClient, never()).fetchAllOrdersAsAdmin();
    }

    @Test
    void assistant_authenticatedOrderQuestion_usesOnlyUsersOwnOrders() {
        when(orderAiClient.fetchMyOrders("cust-1")).thenReturn(List.of(
                new OrderSummaryDto(52, "ORD-CUST1", new BigDecimal("179.98"), "SHIPPED",
                        "cust-1", LocalDateTime.now(), List.of())
        ));
        when(categoryRepository.findAll()).thenReturn(List.of());
        when(productService.findAll()).thenReturn(catalog);

        var res = aiService.assistant(new AiAssistantRequest("What is my order status?", List.of()), "cust-1");

        assertThat(res.content()).contains("ORD-CUST1").contains("SHIPPED");
        verify(orderAiClient, never()).fetchAllOrdersAsAdmin();
    }

    @Test
    void recommendations_usesWishlistCategoryAffinityExcludingWishlistedItem() {
        Category kbCat = Category.builder().id(1).name("Keyboards").build();
        WishlistItem wish = WishlistItem.builder()
                .id(1).customerId("cust-1")
                .product(Product.builder().id(1).name("Keychron").category(kbCat).build())
                .build();
        when(wishlistRepository.findAllByCustomerIdOrderByCreatedAtDesc("cust-1")).thenReturn(List.of(wish));
        when(orderAiClient.fetchMyOrders("cust-1")).thenReturn(List.of(
                new OrderSummaryDto(55, "ORD-55", new BigDecimal("99.99"), "DELIVERED", "cust-1",
                        LocalDateTime.now(), List.of(new OrderLineSummaryDto(1, "Keychron", 1, new BigDecimal("99.99"), new BigDecimal("99.99"))))
        ));
        when(productService.findAll()).thenReturn(catalog);

        var res = aiService.recommendations(null, "cust-1");

        assertThat(res.products()).extracting("id").doesNotContain(1);
        assertThat(res.products()).isNotEmpty();
    }

    @Test
    void adminEndpoints_nonAdmin_throwsForbidden() {
        assertThatThrownBy(() -> aiService.adminSummary("CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> aiService.generateDescription(
                new AiGenerateDescriptionRequest("Desk Lamp", "Accessories", BigDecimal.TEN, null, null),
                "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void adminSummaryAndGenerateDescription_withoutGeminiKey_returnsDeterministicFallback() {
        when(productService.findAll()).thenReturn(catalog);
        when(productService.findLowStockProducts()).thenReturn(List.of(catalog.get(2)));
        when(orderAiClient.fetchAllOrdersAsAdmin()).thenReturn(List.of(
                new OrderSummaryDto(1, "ORD-1", new BigDecimal("250.00"), "CONFIRMED", "c1", LocalDateTime.now(), List.of())
        ));

        var sum = aiService.adminSummary("ADMIN");
        assertThat(sum.mode()).isEqualTo("fallback");
        assertThat(sum.activeProducts()).isEqualTo(4);
        assertThat(sum.lowStockProducts()).isEqualTo(1);
        assertThat(sum.recentRevenue()).isEqualByComparingTo("250.00");

        var desc = aiService.generateDescription(
                new AiGenerateDescriptionRequest("Studio Stand", "Accessories", new BigDecimal("79.00"), null, null),
                "ADMIN"
        );
        assertThat(desc.mode()).isEqualTo("fallback");
        assertThat(desc.generatedDescription()).contains("Studio Stand");
        assertThat(desc.bulletHighlights()).hasSize(3);
    }

    @Test
    void naturalLanguageSearch_parsesInrAndMatchesLaptopBrand() {
        when(categoryRepository.findAll()).thenReturn(List.of(
                Category.builder().id(1).name("Keyboards").build(),
                Category.builder().id(4).name("Laptops").build()
        ));
        when(productService.findAll()).thenReturn(catalog);

        var res = aiService.search(new AiSearchRequest("lenovo laptops under ₹60000 in stock"));

        assertThat(res.detectedCategory()).isEqualTo("Laptops");
        assertThat(res.detectedMaxBudget()).isEqualByComparingTo("60000");
        assertThat(res.products()).extracting("id").containsExactly(4);
    }
}
