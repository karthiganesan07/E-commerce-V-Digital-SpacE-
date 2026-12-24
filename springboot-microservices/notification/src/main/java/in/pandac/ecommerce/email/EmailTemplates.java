package in.pandac.ecommerce.email;

import lombok.Getter;

public enum EmailTemplates {
    PAYMENT_CONFIRMATION("payment-confirmation.html", "Payment successfully processed"),
    ORDER_CONFIRMATION("order-confirmation.html", "Order confirmation"),
    PAYMENT_FAILED("payment-failed.html", "Payment could not be processed"),
    REFUND_PROCESSED("refund-processed.html", "Refund processed - V DigitaL SpacE"),
    REFUND_FAILED("refund-failed.html", "Refund status update - V DigitaL SpacE"),
    ORDER_STATUS_UPDATED("order-status-update.html", "Order status updated"),
    PASSWORD_RESET("password-reset.html", "Reset your V DigitaL SpacE password"),
    EMAIL_VERIFICATION("email-verification.html", "Verify your V DigitaL SpacE email address"),
    RESTOCK_ALERT("restock-alert.html", "Back in Stock at V DigitaL SpacE");

    @Getter
    private final String template;
    @Getter
    private final String subject;

    EmailTemplates(String template, String subject) {
        this.template = template;
        this.subject = subject;
    }
}
