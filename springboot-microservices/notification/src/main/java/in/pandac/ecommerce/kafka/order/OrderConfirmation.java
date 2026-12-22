package in.pandac.ecommerce.kafka.order;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.kafka.payment.PaymentMethod;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderConfirmation(
        String orderReference,
        BigDecimal totalAmount,
        PaymentMethod paymentMethod,
        Customer customer,
        List<Product> products,
        Integer orderId
) {
    public OrderConfirmation(
            String orderReference,
            BigDecimal totalAmount,
            PaymentMethod paymentMethod,
            Customer customer,
            List<Product> products
    ) {
        this(orderReference, totalAmount, paymentMethod, customer, products, null);
    }
}
