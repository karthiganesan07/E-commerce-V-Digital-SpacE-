package in.pandac.ecommerce.email;

import lombok.Getter;

@Getter
public enum EmailTemplates {

    PAYMENT_CONFIRMATION("payment-confirmation.html", "Payment successfully processed"),
    PAYMENT_FAILED("payment-failed.html", "Payment declined for your V DigitaL SpacE order"),
    REFUND_PROCESSED("refund-processed.html", "Refund completed for your V DigitaL SpacE order"),
    REFUND_FAILED("refund-failed.html", "Refund status update for your V DigitaL SpacE order"),
    ORDER_CONFIRMATION("order-confirmation.html", "Order confirmation"),
    ORDER_STATUS_UPDATED("order-status-update.html", "V DigitaL SpacE order status update");

    private final String template;
    private final String subject;

    EmailTemplates(String template, String subject) {
        this.template = template;
        this.subject = subject;
    }
}
