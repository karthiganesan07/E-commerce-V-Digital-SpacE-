package in.pandac.ecommerce.payment;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    public static final String PROVIDER_NAME = "SIMULATED";

    @Override
    public String getName() {
        return PROVIDER_NAME;
    }

    @Override
    public PaymentChargeResult charge(PaymentChargeCommand command) {
        String txId = generateId("TX");
        if (command.simulateFailure()) {
            return new PaymentChargeResult(
                    PaymentStatus.FAILED,
                    txId,
                    "Simulated payment gateway decline triggered for testing.",
                    PROVIDER_NAME
            );
        }
        if (command.amount() == null || command.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return new PaymentChargeResult(
                    PaymentStatus.FAILED,
                    txId,
                    "Payment amount must be greater than zero.",
                    PROVIDER_NAME
            );
        }
        return new PaymentChargeResult(
                PaymentStatus.SUCCEEDED,
                txId,
                null,
                PROVIDER_NAME
        );
    }

    @Override
    public PaymentRefundResult refund(Payment payment, String reason) {
        return new PaymentRefundResult(
                true,
                generateId("RF"),
                null
        );
    }

    private String generateId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 12)
                .toUpperCase(Locale.ROOT);
    }
}
