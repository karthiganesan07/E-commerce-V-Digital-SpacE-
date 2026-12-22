package in.pandac.ecommerce;

import in.pandac.ecommerce.ai.DeterministicAiProvider;
import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryController;
import in.pandac.ecommerce.category.CategoryDtos.CategoryRequest;
import in.pandac.ecommerce.category.CategoryDtos.CategoryResponse;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.category.CategoryService;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.product.*;
import in.pandac.ecommerce.review.ProductReviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProductV5HierarchyDiscountTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private StockMovementLedgerRepository ledgerRepository;
    @Mock
    private ProductReviewRepository reviewRepository;

    private final ProductMapper productMapper = new ProductMapper();

    @Test
    void categoryHierarchy_aggregatesCountsWithoutDoubleCountingAndFiltersTopLevel() {
        Category computers = Category.builder().id(1051).name("Computers").description("Top").build();
        Category laptops = Category.builder().id(551).name("Laptops").description("Sub").parent(computers).build();
        Category components = Category.builder().id(1101).name("Computer Components").description("Top2").build();

        when(categoryRepository.findAllByOrderByNameAsc()).thenReturn(List.of(components, computers, laptops));
        when(productRepository.countActiveCategoryHierarchy()).thenReturn(List.<Object[]>of(
                new Object[]{1051, 551, 1051, 18L}
        ));

        CategoryService catService = new CategoryService(categoryRepository, productRepository);

        List<CategoryResponse> all = catService.findAll(null, null);
        assertThat(all).hasSize(3);
        CategoryResponse computersResp = all.stream().filter(c -> c.id() == 1051).findFirst().orElseThrow();
        CategoryResponse laptopsResp = all.stream().filter(c -> c.id() == 551).findFirst().orElseThrow();
        assertThat(computersResp.parentId()).isNull();
        assertThat(computersResp.productCount()).isEqualTo(18L);
        assertThat(laptopsResp.parentId()).isEqualTo(1051);
        assertThat(laptopsResp.parentName()).isEqualTo("Computers");
        assertThat(laptopsResp.productCount()).isEqualTo(18L);

        List<CategoryResponse> topOnly = catService.findAll(true, null);
        assertThat(topOnly).extracting(CategoryResponse::name).containsExactly("Computer Components", "Computers");

        List<CategoryResponse> subOnly = catService.findAll(false, 1051);
        assertThat(subOnly).extracting(CategoryResponse::name).containsExactly("Laptops");
    }

    @Test
    void categoryDelete_rejectsWhenSubcategoriesExist() {
        when(categoryRepository.existsById(1051)).thenReturn(true);
        when(categoryRepository.existsByParentId(1051)).thenReturn(true);
        CategoryService catService = new CategoryService(categoryRepository, productRepository);

        assertThatThrownBy(() -> catService.delete(1051))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("subcategories");
    }

    @Test
    void categoryUpdate_rejectsSelfParentAndCircularHierarchy() {
        Category computers = Category.builder().id(1051).name("Computers").build();
        Category laptops = Category.builder().id(551).name("Laptops").parent(computers).build();
        when(categoryRepository.findById(1051)).thenReturn(Optional.of(computers));
        when(categoryRepository.findById(551)).thenReturn(Optional.of(laptops));
        CategoryService catService = new CategoryService(categoryRepository, productRepository);

        assertThatThrownBy(() -> catService.update(1051, new CategoryRequest("Computers", "Top", 1051)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("own parent");

        assertThatThrownBy(() -> catService.update(1051, new CategoryRequest("Computers", "Top", 551)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Circular");
    }

    @Test
    void discountPriceValidation_andPurchaseEffectivePriceAndSalesCount() {
        Category top = Category.builder().id(1051).name("Computers").build();
        Category sub = Category.builder().id(551).name("Laptops").parent(top).build();

        ProductService productService = new ProductService(
                productRepository, categoryRepository, ledgerRepository, reviewRepository, productMapper);

        ProductRequest invalidDiscount = new ProductRequest(
                null, "DF-TST-1", "Invalid Discount", "Desc", 5,
                new BigDecimal("10000.00"), 1051, null, null, true, "Dell",
                551, new BigDecimal("12000.00"), "{\"RAM\":\"16GB\"}", true
        );
        assertThatThrownBy(() -> productService.createProduct(invalidDiscount))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Discount price");

        Product validProduct = Product.builder()
                .id(77)
                .sku("DF-LAP-77")
                .name("Inspiron 14 Plus")
                .brand("Dell")
                .description("Creator laptop")
                .availableQuantity(10)
                .price(new BigDecimal("78990.00"))
                .discountPrice(new BigDecimal("71990.00"))
                .specifications("{\"Processor\":\"Core Ultra 7\"}")
                .featured(true)
                .salesCount(5L)
                .category(top)
                .subcategory(sub)
                .active(true)
                .build();

        assertThat(validProduct.getEffectivePrice()).isEqualByComparingTo("71990.00");
        ProductResponse mapped = productMapper.toProductResponse(validProduct, 4.5, 2L);
        assertThat(mapped.discountPrice()).isEqualByComparingTo("71990.00");
        assertThat(mapped.effectivePrice()).isEqualByComparingTo("71990.00");
        assertThat(mapped.subcategoryId()).isEqualTo(551);
        assertThat(mapped.subcategoryName()).isEqualTo("Laptops");
        assertThat(mapped.featured()).isTrue();
        assertThat(mapped.salesCount()).isEqualTo(5L);

        when(productRepository.findAllByIdInOrderById(List.of(77))).thenReturn(List.of(validProduct));
        List<ProductPurchaseResponse> purchased = productService.purchaseProducts(
                List.of(new ProductPurchaseRequest(77, 2))
        );
        assertThat(purchased).hasSize(1);
        assertThat(purchased.get(0).price()).isEqualByComparingTo("71990.00");
        assertThat(validProduct.getAvailableQuantity()).isEqualTo(8.0);
        assertThat(validProduct.getSalesCount()).isEqualTo(7L);

        when(ledgerRepository.existsByOrderReferenceAndProductIdAndMovementType("ORD-1", 77, "RESTORE")).thenReturn(false);
        productService.restoreStock(new StockRestoreRequest("ORD-1", List.of(new ProductPurchaseRequest(77, 2))));
        assertThat(validProduct.getAvailableQuantity()).isEqualTo(10.0);
        assertThat(validProduct.getSalesCount()).isEqualTo(5L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchPaged_supportsPopularityAndFeaturedSortsAndSubcategoryParamsViaController() throws Exception {
        ProductService mockProductService = mock(ProductService.class);
        CategoryService mockCategoryService = mock(CategoryService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new ProductController(mockProductService),
                        new CategoryController(mockCategoryService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        PagedResponse<ProductResponse> pageResp = new PagedResponse<>(List.of(), 0, 12, 0, 0, true, true);
        when(mockProductService.searchPaged("rtx", "Computer Components", "Graphics Cards (GPU)", "NVIDIA",
                true, new BigDecimal("20000"), new BigDecimal("90000"), "in_stock", "popular", false, 0, 12))
                .thenReturn(pageResp);
        when(mockCategoryService.findAll(true, null)).thenReturn(List.of(
                new CategoryResponse(1101, "Computer Components", "Parts", null, null, 53L)
        ));

        mvc.perform(get("/api/v1/products")
                        .param("search", "rtx")
                        .param("category", "Computer Components")
                        .param("subcategory", "Graphics Cards (GPU)")
                        .param("brand", "NVIDIA")
                        .param("featured", "true")
                        .param("minPrice", "20000")
                        .param("maxPrice", "90000")
                        .param("stock", "in_stock")
                        .param("sort", "popular")
                        .param("page", "0")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(12));

        mvc.perform(get("/api/v1/categories").param("topLevelOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Computer Components"))
                .andExpect(jsonPath("$[0].productCount").value(53));

        ProductService realService = new ProductService(
                productRepository, categoryRepository, ledgerRepository, reviewRepository, productMapper);
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 12), 0));

        realService.searchPaged(null, null, null, null, null, null, null, null, "popular", false, 0, 12);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(productRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Sort.Order order = pageableCaptor.getValue().getSort().getOrderFor("salesCount");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void deterministicAiProvider_detectsAbbreviatedSubcategoriesLikeGpuAndCpu() {
        DeterministicAiProvider ai = new DeterministicAiProvider();
        List<String> cats = List.of("Computers", "Computer Components", "Processors (CPU)", "Graphics Cards (GPU)", "Gaming Laptops");

        assertThat(ai.parseNaturalLanguageQuery("best nvidia gpu under 60000", cats).detectedCategory())
                .isEqualTo("Graphics Cards (GPU)");
        assertThat(ai.parseNaturalLanguageQuery("gaming laptop below 100000", cats).detectedCategory())
                .isEqualTo("Gaming Laptops");
    }
}
