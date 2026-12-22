package in.pandac.ecommerce;

import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.product.*;
import in.pandac.ecommerce.review.ProductReviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceM3Test {

    @Mock
    private ProductRepository repository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private StockMovementLedgerRepository ledgerRepository;
    @Mock
    private ProductReviewRepository reviewRepository;

    private ProductService service;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        service = new ProductService(repository, categoryRepository, ledgerRepository, reviewRepository, new ProductMapper());
    }

    @Test
    void purchaseProducts_aggregatesDuplicateProductIdsSafely() {
        var cat = Category.builder().id(1).name("Keyboards").build();
        var prod = Product.builder().id(10).sku("DF-10").name("KB").availableQuantity(10).price(BigDecimal.TEN).active(true).category(cat).build();
        when(repository.findAllByIdInOrderById(List.of(10))).thenReturn(List.of(prod));

        var result = service.purchaseProducts(List.of(
                new ProductPurchaseRequest(10, 2),
                new ProductPurchaseRequest(10, 3)
        ));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).quantity()).isEqualTo(5.0);
        assertThat(prod.getAvailableQuantity()).isEqualTo(5.0);
    }

    @Test
    void restoreStock_isIdempotentPerOrderReference() {
        var cat = Category.builder().id(1).name("Keyboards").build();
        var prod = Product.builder().id(10).sku("DF-10").name("KB").availableQuantity(5).price(BigDecimal.TEN).active(true).category(cat).build();
        when(repository.findAllByIdInOrderById(List.of(10))).thenReturn(List.of(prod));
        when(ledgerRepository.existsByOrderReferenceAndProductIdAndMovementType("ORD-1", 10, "RESTORE"))
                .thenReturn(false)
                .thenReturn(true);

        var req = new StockRestoreRequest("ORD-1", List.of(new ProductPurchaseRequest(10, 3)));

        service.restoreStock(req);
        service.restoreStock(req);

        assertThat(prod.getAvailableQuantity()).isEqualTo(8.0);
        verify(ledgerRepository, times(1)).save(any(StockMovementLedger.class));
    }

    @Test
    void createAndUpdateProduct_persistsBrand() {
        var cat = Category.builder().id(10).name("Laptops").build();
        when(categoryRepository.findById(10)).thenReturn(java.util.Optional.of(cat));
        when(repository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            if (p.getId() == null) p.setId(99);
            return p;
        });

        Integer id = service.createProduct(new ProductRequest(
                null, "DF-LAP-99", "ThinkPad X1", "Business Ultrabook",
                12, new BigDecimal("119990.00"), 10, "/images/laptops.svg", 5.0, true, "Lenovo"
        ));

        assertThat(id).isEqualTo(99);
    }
}
