package in.pandac.ecommerce.admin;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.config.InternalServiceAuthFilter;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderRepository;
import in.pandac.ecommerce.order.OrderStatus;
import in.pandac.ecommerce.orderline.OrderLine;
import in.pandac.ecommerce.orderline.OrderLineRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@Slf4j
public class AdminOpsService {

    private final OrderRepository orderRepository;
    private final OrderLineRepository orderLineRepository;
    private final RestClient productClient;
    private final RestClient customerClient;
    private final String internalToken;

    public AdminOpsService(
            OrderRepository orderRepository,
            OrderLineRepository orderLineRepository,
            String productUrl,
            String customerUrl
    ) {
        this(orderRepository, orderLineRepository, productUrl, customerUrl, "");
    }

    @Autowired
    public AdminOpsService(
            OrderRepository orderRepository,
            OrderLineRepository orderLineRepository,
            @Value("${application.config.product-url:http://localhost:8050/api/v1/products}") String productUrl,
            @Value("${application.config.customer-url:http://localhost:8090/api/v1/customers}") String customerUrl,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        this.orderRepository = orderRepository;
        this.orderLineRepository = orderLineRepository;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(4));
        this.productClient = RestClient.builder().baseUrl(productUrl).requestFactory(factory).build();
        this.customerClient = RestClient.builder().baseUrl(customerUrl).requestFactory(factory).build();
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    public AdminAnalyticsResponse getAnalytics(String role) {
        requireAdmin(role);
        List<Order> allOrders = orderRepository.findAllByOrderByCreatedDateDesc();
        List<OrderLine> allLines = orderLineRepository.findAll();

        BigDecimal totalRevenue = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        long revenueOrderCount = 0;
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (OrderStatus st : OrderStatus.values()) {
            statusCounts.put(st.name(), 0L);
        }
        Map<String, DayAccumulator> byDay = new TreeMap<>();

        for (Order o : allOrders) {
            String st = o.getStatus() != null ? o.getStatus().name() : OrderStatus.CONFIRMED.name();
            statusCounts.merge(st, 1L, Long::sum);

            boolean countsAsRevenue = o.getStatus() != OrderStatus.CANCELLED
                    && o.getStatus() != OrderStatus.PAYMENT_FAILED;
            BigDecimal amt = o.getTotalAmount() != null ? o.getTotalAmount() : BigDecimal.ZERO;
            String day = o.getCreatedDate() != null ? o.getCreatedDate().toLocalDate().toString() : "legacy";
            DayAccumulator acc = byDay.computeIfAbsent(day, k -> new DayAccumulator());
            acc.orders++;

            if (countsAsRevenue) {
                totalRevenue = totalRevenue.add(amt);
                revenueOrderCount++;
                acc.revenue = acc.revenue.add(amt);
            }
        }
        totalRevenue = totalRevenue.setScale(2, RoundingMode.HALF_UP);
        BigDecimal avgOrderValue = revenueOrderCount > 0
                ? totalRevenue.divide(BigDecimal.valueOf(revenueOrderCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        Map<Integer, OrderStatus> orderStatusByOrderId = new HashMap<>();
        for (Order o : allOrders) {
            orderStatusByOrderId.put(o.getId(), o.getStatus());
        }
        Map<Integer, ProductSalesAcc> productSales = new HashMap<>();
        for (OrderLine line : allLines) {
            if (line.getOrder() == null || line.getProductId() == null) continue;
            OrderStatus os = orderStatusByOrderId.get(line.getOrder().getId());
            if (os == OrderStatus.CANCELLED || os == OrderStatus.PAYMENT_FAILED) continue;

            ProductSalesAcc acc = productSales.computeIfAbsent(
                    line.getProductId(),
                    k -> new ProductSalesAcc(line.getProductId(),
                            line.getProductName() != null ? line.getProductName() : "Product #" + line.getProductId())
            );
            acc.unitsSold += line.getQuantity();
            if (line.getLineTotal() != null) {
                acc.revenue = acc.revenue.add(line.getLineTotal());
            }
        }

        List<StatusBreakdown> ordersByStatus = statusCounts.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .map(e -> new StatusBreakdown(e.getKey(), e.getValue()))
                .toList();

        List<RevenueSeriesPoint> revenueByDate = byDay.entrySet().stream()
                .map(e -> new RevenueSeriesPoint(e.getKey(),
                        e.getValue().revenue.setScale(2, RoundingMode.HALF_UP),
                        e.getValue().orders))
                .toList();

        List<TopProductStat> topProducts = productSales.values().stream()
                .sorted(Comparator.comparingDouble((ProductSalesAcc a) -> a.unitsSold).reversed())
                .limit(6)
                .map(a -> new TopProductStat(a.productId, a.productName, a.unitsSold,
                        a.revenue.setScale(2, RoundingMode.HALF_UP)))
                .toList();

        List<ProductSummaryItem> allProducts = fetchProducts(true);
        long activeProductsCount = allProducts.stream().filter(ProductSummaryItem::active).count();
        long lowStockCount = allProducts.stream().filter(p -> p.active() && p.lowStock()).count();
        long totalCustomers = fetchCustomerCount();

        return new AdminAnalyticsResponse(
                totalRevenue,
                allOrders.size(),
                avgOrderValue,
                totalCustomers,
                activeProductsCount,
                lowStockCount,
                ordersByStatus,
                revenueByDate,
                topProducts
        );
    }

    public String exportOrdersCsv(String role) {
        requireAdmin(role);
        List<Order> orders = orderRepository.findAllByOrderByCreatedDateDesc();
        StringBuilder sb = new StringBuilder();
        sb.append("id,reference,status,customerId,subtotalAmount,discountAmount,couponCode,totalAmount,paymentMethod,createdDate\r\n");
        for (Order o : orders) {
            sb.append(csvCell(o.getId())).append(',')
                    .append(csvCell(o.getReference())).append(',')
                    .append(csvCell(o.getStatus())).append(',')
                    .append(csvCell(o.getCustomerId())).append(',')
                    .append(csvCell(o.getSubtotalAmount())).append(',')
                    .append(csvCell(o.getDiscountAmount())).append(',')
                    .append(csvCell(o.getCouponCode())).append(',')
                    .append(csvCell(o.getTotalAmount())).append(',')
                    .append(csvCell(o.getPaymentMethod())).append(',')
                    .append(csvCell(o.getCreatedDate()))
                    .append("\r\n");
        }
        return sb.toString();
    }

    public String exportInventoryCsv(String role) {
        requireAdmin(role);
        List<ProductSummaryItem> products = fetchProducts(true);
        StringBuilder sb = new StringBuilder();
        sb.append("id,sku,name,categoryName,price,availableQuantity,lowStockThreshold,lowStock,active,averageRating,reviewCount\r\n");
        for (ProductSummaryItem p : products) {
            sb.append(csvCell(p.id())).append(',')
                    .append(csvCell(p.sku())).append(',')
                    .append(csvCell(p.name())).append(',')
                    .append(csvCell(p.categoryName())).append(',')
                    .append(csvCell(p.price())).append(',')
                    .append(csvCell(p.availableQuantity())).append(',')
                    .append(csvCell(p.lowStockThreshold())).append(',')
                    .append(csvCell(p.lowStock())).append(',')
                    .append(csvCell(p.active())).append(',')
                    .append(csvCell(p.averageRating())).append(',')
                    .append(csvCell(p.reviewCount()))
                    .append("\r\n");
        }
        return sb.toString();
    }

    public static String csvCell(Object raw) {
        if (raw == null) {
            return "";
        }
        String text = String.valueOf(raw);
        if (!text.isEmpty()) {
            char first = text.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                text = "'" + text;
            }
        }
        boolean needsQuotes = text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r");
        if (needsQuotes) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    protected List<ProductSummaryItem> fetchProducts(boolean includeInactive) {
        try {
            List<ProductSummaryItem> list = productClient.get()
                    .uri(uriBuilder -> uriBuilder.queryParam("includeInactive", includeInactive).build())
                    .headers(h -> {
                        h.set("X-User-Role", "ADMIN");
                        if (!internalToken.isEmpty()) h.set(InternalServiceAuthFilter.HEADER, internalToken);
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list : List.of();
        } catch (Exception ex) {
            log.warn("Unable to fetch product inventory for admin analytics/export err={}", ex.getMessage());
            return List.of();
        }
    }

    protected long fetchCustomerCount() {
        try {
            List<Map<String, Object>> list = customerClient.get()
                    .headers(h -> {
                        h.set("X-User-Role", "ADMIN");
                        if (!internalToken.isEmpty()) h.set(InternalServiceAuthFilter.HEADER, internalToken);
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return list != null ? list.size() : 0L;
        } catch (Exception ex) {
            log.warn("Unable to fetch customer count for admin analytics err={}", ex.getMessage());
            return 0L;
        }
    }

    private void requireAdmin(String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Administrator privileges are required.");
        }
    }

    private static class DayAccumulator {
        BigDecimal revenue = BigDecimal.ZERO;
        long orders = 0;
    }

    private static class ProductSalesAcc {
        final Integer productId;
        final String productName;
        double unitsSold = 0;
        BigDecimal revenue = BigDecimal.ZERO;

        ProductSalesAcc(Integer productId, String productName) {
            this.productId = productId;
            this.productName = productName;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductSummaryItem(
            Integer id,
            String sku,
            String name,
            String categoryName,
            BigDecimal price,
            double availableQuantity,
            double lowStockThreshold,
            boolean lowStock,
            boolean active,
            double averageRating,
            long reviewCount
    ) {}

    public record StatusBreakdown(String status, long count) {}

    public record RevenueSeriesPoint(String date, BigDecimal revenue, long orders) {}

    public record TopProductStat(Integer productId, String productName, double unitsSold, BigDecimal revenue) {}

    public record AdminAnalyticsResponse(
            BigDecimal totalRevenue,
            long totalOrders,
            BigDecimal averageOrderValue,
            long totalCustomers,
            long activeProductsCount,
            long lowStockCount,
            List<StatusBreakdown> ordersByStatus,
            List<RevenueSeriesPoint> revenueByDate,
            List<TopProductStat> topProducts
    ) {}
}
