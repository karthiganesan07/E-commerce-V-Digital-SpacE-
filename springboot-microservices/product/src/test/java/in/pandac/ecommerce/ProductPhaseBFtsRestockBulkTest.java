package in.pandac.ecommerce;

import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.pricing.BulkDiscountType;
import in.pandac.ecommerce.pricing.BulkPricingController;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkPricingRuleRequest;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkQuoteItemRequest;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkQuoteRequest;
import in.pandac.ecommerce.pricing.BulkPricingRule;
import in.pandac.ecommerce.pricing.BulkPricingRuleRepository;
import in.pandac.ecommerce.pricing.BulkPricingService;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductMapper;
import in.pandac.ecommerce.product.ProductRepository;
import in.pandac.ecommerce.product.ProductRequest;
import in.pandac.ecommerce.product.ProductService;
import in.pandac.ecommerce.product.StockMovementLedgerRepository;
import in.pandac.ecommerce.restock.RestockAlertController;
import in.pandac.ecommerce.restock.RestockAlertService;
import in.pandac.ecommerce.restock.RestockNotificationEvent;
import in.pandac.ecommerce.restock.RestockProducer;
import in.pandac.ecommerce.restock.RestockSubscription;
import in.pandac.ecommerce.restock.RestockSubscriptionRepository;
import in.pandac.ecommerce.restock.RestockSubscriptionStatus;
import in.pandac.ecommerce.review.ProductReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProductPhaseBFtsRestockBulkTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private StockMovementLedgerRepository ledgerRepository;
    @Mock
    private ProductReviewRepository reviewRepository;
    @Mock
    private RestockSubscriptionRepository restockRepository;
    @Mock
    private RestockProducer restockProducer;
    @Mock
    private BulkPricingRuleRepository bulkRuleRepository;

    private RestockAlertService restockService;
    private BulkPricingService bulkPricingService;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        restockService = new RestockAlertService(restockRepository, productRepository, restockProducer);
        bulkPricingService = new BulkPricingService(bulkRuleRepository, productRepository, categoryRepository);
        productService = new ProductService(
                productRepository,
                categoryRepository,
                ledgerRepository,
                reviewRepository,
                new ProductMapper(),
                restockService
        );
        lenient().when(reviewRepository.summarizeRatingsForProducts(any())).thenReturn(List.of());
    }

    @Test
    void fts_ranksMatchingIdsAndHandlesMalformedQuerySafely() {
        Product p1 = Product.builder().id(101).sku("DF-RTR-01").name("Archer AX55 Router").price(new BigDecimal("4999.00")).availableQuantity(10).active(true).build();
        Product p2 = Product.builder().id(102).sku("DF-RTR-02").name("Pro Wi-Fi 6 Router").price(new BigDecimal("8999.00")).availableQuantity(5).active(true).build();

        when(productRepository.searchFullTextIds("router")).thenReturn(List.of(102, 101));
        when(productRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(p1, p2));

        var results = productService.searchList("router!", null, null, null, null, null, null, null, null, false);
        assertThat(results).extracting(r -> r.id()).containsExactly(102, 101);

        // Punctuation-only query skips malformed native query and never throws
        when(productRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());
        var empty = productService.searchList("!!!---", null, null, null, null, null, null, null, null, false);
        assertThat(empty).isEmpty();
        verify(productRepository, never()).searchFullTextIds("!!!");
    }

    @Test
    void restock_deduplicatesSubscriptionsAndFiresOnlyOnZeroToPositiveTransition() {
        Product p = Product.builder()
                .id(55)
                .sku("DF-GPU-55")
                .name("RTX GPU")
                .price(new BigDecimal("45000.00"))
                .availableQuantity(0.0)
                .active(true)
                .build();
        when(productRepository.findById(55)).thenReturn(Optional.of(p));

        RestockSubscription sub = RestockSubscription.builder()
                .id(1L)
                .customerId("c-1")
                .customerEmail("c1@example.com")
                .productId(55)
                .status(RestockSubscriptionStatus.NOTIFIED)
                .notifyInApp(true)
                .notifyEmail(true)
                .build();
        when(restockRepository.findByCustomerIdAndProductId("c-1", 55)).thenReturn(Optional.of(sub));
        when(restockRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Re-subscribing reactivates existing row instead of duplicating
        var subscribed = restockService.subscribe(55, "c-1", "c1@example.com", true, true);
        assertThat(subscribed.status()).isEqualTo("ACTIVE");

        // Normal stock update (10 -> 15) must NOT trigger notifications
        assertThat(restockService.notifySubscribersOnRestock(p, 10.0, 15.0)).isZero();

        // Transition 0 -> 8 triggers notification once and marks NOTIFIED
        when(restockRepository.findAllByProductIdAndStatus(55, RestockSubscriptionStatus.ACTIVE))
                .thenReturn(List.of(sub));
        Category cat = new Category();
        cat.setId(1);
        cat.setName("Components");
        p.setCategory(cat);
        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        when(productRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(reviewRepository.summarizeRatingForProduct(55)).thenReturn(new Object[]{0.0, 0L});

        productService.updateProduct(55, new ProductRequest(
                55, "DF-GPU-55", "RTX GPU", "Description here", 8.0, new BigDecimal("45000.00"),
                1, null, 5.0, true, "NVIDIA"
        ));

        assertThat(sub.getStatus()).isEqualTo(RestockSubscriptionStatus.NOTIFIED);
        assertThat(sub.getNotifiedAt()).isNotNull();
        var evCaptor = ArgumentCaptor.forClass(RestockNotificationEvent.class);
        verify(restockProducer).sendRestockEvent(evCaptor.capture());
        assertThat(evCaptor.getValue().customerId()).isEqualTo("c-1");
        assertThat(evCaptor.getValue().newQuantity()).isEqualTo(8.0);
    }

    @Test
    void bulkPricing_resolvesPrecedenceClampsZeroAndRejectsOverlap() {
        Category top = new Category();
        top.setId(1);
        top.setName("Cables");
        Category sub = new Category();
        sub.setId(2);
        sub.setName("LAN");
        sub.setParent(top);
        Product prod = Product.builder()
                .id(70)
                .sku("DF-LAN-01")
                .name("Cat6 Cable")
                .price(new BigDecimal("500.00"))
                .category(top)
                .subcategory(sub)
                .availableQuantity(100)
                .active(true)
                .build();

        BulkPricingRule catRule = BulkPricingRule.builder()
                .id(1L).name("Category 10+").categoryId(1).minQuantity(10)
                .discountType(BulkDiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .priority(10).active(true).build();
        BulkPricingRule prodRule = BulkPricingRule.builder()
                .id(2L).name("Product 5+ Fixed").productId(70).minQuantity(5)
                .discountType(BulkDiscountType.FIXED_PER_UNIT).discountValue(new BigDecimal("100.00"))
                .priority(5).active(true).build();

        when(productRepository.findAllByIdInOrderById(List.of(70))).thenReturn(List.of(prod));
        when(bulkRuleRepository.findCandidateRules(eq(70), any())).thenReturn(List.of(catRule, prodRule));

        // Qty 4 -> no bulk rule qualifies
        var q4 = bulkPricingService.quoteCartOrOrder(new BulkQuoteRequest(List.of(new BulkQuoteItemRequest(70, 4))));
        assertThat(q4.bulkDiscountTotal()).isEqualByComparingTo("0.00");
        assertThat(q4.subtotalAfterBulk()).isEqualByComparingTo("2000.00");

        // Qty 10 -> product-specific rule beats category rule even though catRule priority > prodRule priority
        var q10 = bulkPricingService.quoteCartOrOrder(new BulkQuoteRequest(List.of(new BulkQuoteItemRequest(70, 10))));
        assertThat(q10.lines().get(0).bulkUnitPrice()).isEqualByComparingTo("400.00");
        assertThat(q10.bulkDiscountTotal()).isEqualByComparingTo("1000.00");
        assertThat(q10.subtotalAfterBulk()).isEqualByComparingTo("4000.00");

        // Never produces negative price
        BulkPricingRule extreme = BulkPricingRule.builder()
                .discountType(BulkDiscountType.FIXED_PER_UNIT).discountValue(new BigDecimal("9999.00")).build();
        assertThat(bulkPricingService.computeUnitPrice(new BigDecimal("500.00"), extreme))
                .isEqualByComparingTo("0.00");

        // Overlapping active rule at same priority throws ConflictException
        when(productRepository.existsById(70)).thenReturn(true);
        when(bulkRuleRepository.findAllByActiveTrueOrderByPriorityDescMinQuantityAscIdAsc())
                .thenReturn(List.of(prodRule));
        assertThatThrownBy(() -> bulkPricingService.createRule(
                new BulkPricingRuleRequest("Overlap", 70, null, 3, 8, BulkDiscountType.PERCENTAGE,
                        new BigDecimal("5.00"), LocalDateTime.now().minusDays(1), null, 5, true),
                "ADMIN"
        )).isInstanceOf(ConflictException.class);

        // Customer blocked from Admin rule creation
        assertThatThrownBy(() -> bulkPricingService.createRule(
                new BulkPricingRuleRequest("NoAuth", 70, null, 20, null, BulkDiscountType.PERCENTAGE,
                        new BigDecimal("5.00"), null, null, 5, true),
                "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void mockMvc_restockAndBulkPricingEndpoints() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new RestockAlertController(restockService),
                        new BulkPricingController(bulkPricingService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(get("/api/v1/restock-alerts/me"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/bulk-pricing")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Rule",
                                  "productId": 1,
                                  "minQuantity": 5,
                                  "discountType": "PERCENTAGE",
                                  "discountValue": 10
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Delete endpoint enforces ADMIN RBAC and executes 204 for ADMIN
        mvc.perform(delete("/api/v1/bulk-pricing/34")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        BulkPricingRule existingRule = BulkPricingRule.builder()
                .id(34L).name("Temp Rule").productId(1).minQuantity(5)
                .discountType(BulkDiscountType.PERCENTAGE).discountValue(new BigDecimal("5.00"))
                .priority(10).active(true).build();
        when(bulkRuleRepository.findById(34L)).thenReturn(Optional.of(existingRule));

        mvc.perform(delete("/api/v1/bulk-pricing/34")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isNoContent());
        verify(bulkRuleRepository).delete(existingRule);

        // Unsupported HTTP method returns 405 Method Not Allowed (never 500)
        mvc.perform(patch("/api/v1/bulk-pricing/34")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
