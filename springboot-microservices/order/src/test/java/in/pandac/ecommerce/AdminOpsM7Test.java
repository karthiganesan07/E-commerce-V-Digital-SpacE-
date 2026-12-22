package in.pandac.ecommerce;

import in.pandac.ecommerce.admin.AdminOpsService;
import in.pandac.ecommerce.admin.AdminOpsService.AdminAnalyticsResponse;
import in.pandac.ecommerce.admin.AdminOpsService.ProductSummaryItem;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.order.PaymentMethod;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminOpsM7Test {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderLineRepository orderLineRepository;

    private AdminOpsService service;

    @BeforeEach
    void setUp() {
        service = new AdminOpsService(orderRepository, orderLineRepository, "http://localhost:8050/api/v1/products", "http://localhost:8090/api/v1/customers") {
            @Override
            protected List<ProductSummaryItem> fetchProducts(boolean includeInactive) {
                return List.of(
                        new ProductSummaryItem(1, "DF-1", "=HYPERLINK(\"bad\")", "Keyboards",
                                new BigDecimal("99.99"), 3, 5, true, true, 4.9, 5)
                );
            }

            @Override
            protected long fetchCustomerCount() {
                return 4L;
            }
        };
    }

    @Test
    void getAnalytics_excludesCancelledAndPaymentFailedFromRevenue() {
        Order confirmed = Order.builder().id(1).reference("ORD-1").status(OrderStatus.CONFIRMED)
                .totalAmount(new BigDecimal("199.98")).createdDate(LocalDateTime.now()).build();
        Order cancelled = Order.builder().id(2).reference("ORD-2").status(OrderStatus.CANCELLED)
                .totalAmount(new BigDecimal("500.00")).createdDate(LocalDateTime.now()).build();
        Order failed = Order.builder().id(3).reference("ORD-3").status(OrderStatus.PAYMENT_FAILED)
                .totalAmount(new BigDecimal("300.00")).createdDate(LocalDateTime.now()).build();

        when(orderRepository.findAllByOrderByCreatedDateDesc()).thenReturn(List.of(confirmed, cancelled, failed));
        when(orderLineRepository.findAll()).thenReturn(List.of(
                OrderLine.builder().id(1).order(confirmed).productId(1).productName("KB").quantity(2).lineTotal(new BigDecimal("199.98")).build(),
                OrderLine.builder().id(2).order(cancelled).productId(1).productName("KB").quantity(5).lineTotal(new BigDecimal("500.00")).build()
        ));

        AdminAnalyticsResponse res = service.getAnalytics("ADMIN");

        assertThat(res.totalRevenue()).isEqualByComparingTo("199.98");
        assertThat(res.totalOrders()).isEqualTo(3);
        assertThat(res.averageOrderValue()).isEqualByComparingTo("199.98");
        assertThat(res.totalCustomers()).isEqualTo(4);
        assertThat(res.lowStockCount()).isEqualTo(1);
        assertThat(res.topProducts().get(0).unitsSold()).isEqualTo(2.0);
    }

    @Test
    void csvExport_neutralizesFormulaInjectionPrefixes() {
        when(orderRepository.findAllByOrderByCreatedDateDesc()).thenReturn(List.of(
                Order.builder().id(1).reference("+CMD|calc").status(OrderStatus.CONFIRMED)
                        .customerId("c1").totalAmount(BigDecimal.TEN).paymentMethod(PaymentMethod.VISA)
                        .createdDate(LocalDateTime.now()).build()
        ));

        String ordersCsv = service.exportOrdersCsv("ADMIN");
        String inventoryCsv = service.exportInventoryCsv("ADMIN");

        assertThat(ordersCsv).contains("'+CMD|calc");
        assertThat(inventoryCsv).contains("'=HYPERLINK(");
    }

    @Test
    void adminEndpoints_nonAdmin_throwsForbidden() {
        assertThatThrownBy(() -> service.getAnalytics("CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.exportOrdersCsv("CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }
}
