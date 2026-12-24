package in.pandac.ecommerce.kafka;

import in.pandac.ecommerce.config.CorrelationIdFilter;
import in.pandac.ecommerce.email.BillingAttachmentClient;
import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.kafka.order.OrderConfirmation;
import in.pandac.ecommerce.kafka.order.OrderStatusEvent;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.notification.CustomerLookupClient;
import in.pandac.ecommerce.notification.CustomerLookupClient.CustomerProfile;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

@Service
@Slf4j
public class NotificationsConsumer {

    private static final DateTimeFormatter EMAIL_DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private final NotificationRepository repository;
    private final EmailService emailService;
    private final CustomerLookupClient customerLookupClient;
    private final BillingAttachmentClient billingAttachmentClient;

    public NotificationsConsumer(NotificationRepository repository, EmailService emailService) {
        this(repository, emailService, null, null);
    }

    public NotificationsConsumer(
            NotificationRepository repository,
            EmailService emailService,
            CustomerLookupClient customerLookupClient
    ) {
        this(repository, emailService, customerLookupClient, null);
    }

    @Autowired
    public NotificationsConsumer(
            NotificationRepository repository,
            EmailService emailService,
            CustomerLookupClient customerLookupClient,
            BillingAttachmentClient billingAttachmentClient
    ) {
        this.repository = repository;
        this.emailService = emailService;
        this.customerLookupClient = customerLookupClient;
        this.billingAttachmentClient = billingAttachmentClient;
    }

    @KafkaListener(topics = "payment-topic", groupId = "paymentGroup")
    public void consumePaymentNotification(
            PaymentConfirmation confirmation,
            @Header(name = CorrelationIdFilter.HEADER, required = false) String correlationId
    ) {
        bindCorrelationId(correlationId);
        try {
            if (confirmation == null || confirmation.orderReference() == null || confirmation.orderReference().isBlank()) {
                throw new IllegalArgumentException("Malformed payment notification payload: orderReference is required.");
            }
            String status = confirmation.paymentStatus() != null ? confirmation.paymentStatus().toUpperCase() : "SUCCEEDED";
            // Resolve registered customer email when omitted on gateway/webhook refund or payment events
            ResolvedRecipient recipient = resolveCustomerRecipient(
                    confirmation.customerId(),
                    confirmation.customerEmail(),
                    confirmation.customerFirstname(),
                    confirmation.customerLastname()
            );
            String customerName = recipient.name();
            String customerEmail = recipient.email();
            LocalDateTime now = LocalDateTime.now();

            boolean isRefundStatus = status.startsWith("REFUND");
            String refundRef = firstNonBlank(
                    confirmation.refundId(),
                    confirmation.transactionId(),
                    confirmation.orderReference()
            );
            String formattedRefundDate = formatRefundDate(confirmation.refundDate(), now);

            NotificationType type;
            String title;
            String message;
            switch (status) {
                case "FAILED" -> {
                    type = NotificationType.PAYMENT_FAILED;
                    title = "Payment Declined";
                    message = "Payment of ₹" + confirmation.amount() + " for order " + confirmation.orderReference()
                            + " failed: " + (confirmation.failureReason() != null ? confirmation.failureReason() : "Declined");
                }
                case "REFUND_PENDING" -> {
                    type = NotificationType.ORDER_STATUS_UPDATED;
                    title = "Refund Pending";
                    message = "Refund of ₹" + confirmation.amount() + " for order " + confirmation.orderReference()
                            + " has been initiated and is pending confirmation.";
                }
                case "REFUND_PROCESSING" -> {
                    type = NotificationType.ORDER_STATUS_UPDATED;
                    title = "Refund Processing";
                    message = "Refund of ₹" + confirmation.amount() + " for order " + confirmation.orderReference()
                            + " is currently processing on the payment gateway.";
                }
                case "REFUND_FAILED" -> {
                    type = NotificationType.PAYMENT_FAILED;
                    title = "Refund Failed";
                    message = "Refund of ₹" + confirmation.amount() + " for order " + confirmation.orderReference()
                            + " failed: " + (confirmation.failureReason() != null ? confirmation.failureReason() : "Unable to process refund");
                }
                case "REFUNDED" -> {
                    type = NotificationType.PAYMENT_REFUNDED;
                    title = "Payment Refunded";
                    message = "Refund of ₹" + confirmation.amount() + " for order " + confirmation.orderReference()
                            + " was processed" + (confirmation.refundId() != null && !confirmation.refundId().isBlank()
                            ? " (Ref: " + confirmation.refundId() + ")." : ".");
                }
                default -> {
                    type = NotificationType.PAYMENT_CONFIRMATION;
                    title = "Payment Confirmed";
                    message = "Payment of ₹" + confirmation.amount() + " for order " + confirmation.orderReference() + " succeeded.";
                }
            }

            boolean customerSavedNow = true;
            if (confirmation.customerId() != null && !confirmation.customerId().isBlank()) {
                String customerDedupeKey = isRefundStatus
                        ? buildRefundDedupeKey(status, confirmation.orderId(), refundRef, "CUSTOMER")
                        : null;
                customerSavedNow = saveIfNotDuplicate(Notification.builder()
                        .type(type)
                        .notificationDate(now)
                        .recipientCustomerId(confirmation.customerId())
                        .recipientRole("CUSTOMER")
                        .dedupeKey(customerDedupeKey)
                        .title(title)
                        .message(message)
                        .orderId(confirmation.orderId())
                        .orderReference(confirmation.orderReference())
                        .paymentConfirmation(confirmation)
                        .build());
            } else if (isRefundStatus) {
                customerSavedNow = false;
            }

            if ("FAILED".equals(status) || "REFUNDED".equals(status) || "REFUND_FAILED".equals(status)) {
                String adminDedupeKey = isRefundStatus
                        ? buildRefundDedupeKey(status, confirmation.orderId(), refundRef, "ADMIN")
                        : null;
                saveIfNotDuplicate(Notification.builder()
                        .type(type)
                        .notificationDate(now)
                        .recipientRole("ADMIN")
                        .dedupeKey(adminDedupeKey)
                        .title(title + " (" + confirmation.orderReference() + ")")
                        .message(message)
                        .orderId(confirmation.orderId())
                        .orderReference(confirmation.orderReference())
                        .paymentConfirmation(confirmation)
                        .build());
            }

            if (!customerEmail.isBlank()) {
                if ("FAILED".equals(status)) {
                    emailService.sendPaymentFailureEmail(
                            customerEmail,
                            customerName,
                            confirmation.amount(),
                            confirmation.orderReference(),
                            confirmation.failureReason()
                    );
                } else if ("SUCCEEDED".equals(status)) {
                    var invoiceAttachment = (billingAttachmentClient != null && confirmation.orderId() != null)
                            ? billingAttachmentClient.fetchInvoicePdf(confirmation.orderId())
                            : java.util.Optional.<EmailService.EmailAttachment>empty();
                    if (invoiceAttachment.isPresent()) {
                        emailService.sendPaymentSuccessEmailWithAttachment(
                                customerEmail,
                                customerName,
                                confirmation.amount(),
                                confirmation.orderReference(),
                                invoiceAttachment.get()
                        );
                    } else {
                        emailService.sendPaymentSuccessEmail(
                                customerEmail,
                                customerName,
                                confirmation.amount(),
                                confirmation.orderReference()
                        );
                    }
                } else if ("REFUNDED".equals(status)) {
                    if (customerSavedNow) {
                        var cnAttachment = (billingAttachmentClient != null && confirmation.orderId() != null)
                                ? billingAttachmentClient.fetchCreditNotePdf(confirmation.orderId())
                                : java.util.Optional.<EmailService.EmailAttachment>empty();
                        if (cnAttachment.isPresent()) {
                            emailService.sendRefundSuccessEmailWithAttachment(
                                    customerEmail,
                                    customerName,
                                    confirmation.orderId(),
                                    confirmation.orderReference(),
                                    confirmation.amount(),
                                    "REFUNDED",
                                    refundRef,
                                    formattedRefundDate,
                                    confirmation.failureReason(),
                                    cnAttachment.get()
                            );
                        } else {
                            emailService.sendRefundSuccessEmail(
                                    customerEmail,
                                    customerName,
                                    confirmation.orderId(),
                                    confirmation.orderReference(),
                                    confirmation.amount(),
                                    "REFUNDED",
                                    refundRef,
                                    formattedRefundDate,
                                    confirmation.failureReason()
                            );
                        }
                    } else {
                        log.info("Skipping duplicate refund success email orderRef={} refundRef={}",
                                confirmation.orderReference(), refundRef);
                    }
                } else if ("REFUND_FAILED".equals(status)) {
                    if (customerSavedNow) {
                        emailService.sendRefundFailureEmail(
                                customerEmail,
                                customerName,
                                confirmation.orderId(),
                                confirmation.orderReference(),
                                confirmation.amount(),
                                "REFUND_FAILED",
                                refundRef,
                                formattedRefundDate,
                                confirmation.failureReason()
                        );
                    } else {
                        log.info("Skipping duplicate refund failure email orderRef={} refundRef={}",
                                confirmation.orderReference(), refundRef);
                    }
                }
            }
            log.info("Processed payment notification orderRef={} status={} duplicateSkipped={}",
                    confirmation.orderReference(), status, isRefundStatus && !customerSavedNow);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    @KafkaListener(topics = "order-topic", groupId = "orderGroup")
    public void consumeOrderConfirmationNotifications(
            OrderConfirmation orderConfirmation,
            @Header(name = CorrelationIdFilter.HEADER, required = false) String correlationId
    ) {
        bindCorrelationId(correlationId);
        try {
            if (orderConfirmation == null || orderConfirmation.orderReference() == null || orderConfirmation.orderReference().isBlank()) {
                throw new IllegalArgumentException("Malformed order confirmation payload: orderReference is required.");
            }
            LocalDateTime now = LocalDateTime.now();
            String customerId = orderConfirmation.customer() != null ? orderConfirmation.customer().id() : null;
            ResolvedRecipient recipient = resolveCustomerRecipient(
                    customerId,
                    orderConfirmation.customer() != null ? orderConfirmation.customer().email() : null,
                    orderConfirmation.customer() != null ? orderConfirmation.customer().firstname() : null,
                    orderConfirmation.customer() != null ? orderConfirmation.customer().lastname() : null
            );
            String customerName = recipient.name();
            String customerEmail = recipient.email();
            String msg = "Order " + orderConfirmation.orderReference()
                    + " totaling INR " + orderConfirmation.totalAmount() + " has been confirmed.";

            if (customerId != null && !customerId.isBlank()) {
                repository.save(Notification.builder()
                        .type(NotificationType.ORDER_CONFIRMATION)
                        .notificationDate(now)
                        .recipientCustomerId(customerId)
                        .recipientRole("CUSTOMER")
                        .title("Order Confirmed")
                        .message(msg)
                        .orderId(orderConfirmation.orderId())
                        .orderReference(orderConfirmation.orderReference())
                        .orderConfirmation(orderConfirmation)
                        .build());
            }

            repository.save(Notification.builder()
                    .type(NotificationType.ORDER_CONFIRMATION)
                    .notificationDate(now)
                    .recipientRole("ADMIN")
                    .title("New Order: " + orderConfirmation.orderReference())
                    .message(customerName + " placed order " + orderConfirmation.orderReference()
                            + " (INR " + orderConfirmation.totalAmount() + ").")
                    .orderId(orderConfirmation.orderId())
                    .orderReference(orderConfirmation.orderReference())
                    .orderConfirmation(orderConfirmation)
                    .build());

            if (!customerEmail.isBlank()) {
                emailService.sendOrderSuccessEmail(
                        customerEmail,
                        customerName,
                        orderConfirmation.totalAmount(),
                        orderConfirmation.orderReference(),
                        orderConfirmation.products()
                );
            }
            log.info("Processed order confirmation orderRef={}", orderConfirmation.orderReference());
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    @KafkaListener(topics = "order-status-topic", groupId = "orderStatusGroup")
    public void consumeOrderStatusUpdate(
            OrderStatusEvent event,
            @Header(name = CorrelationIdFilter.HEADER, required = false) String correlationId
    ) {
        bindCorrelationId(correlationId);
        try {
            if (event == null || event.orderReference() == null || event.newStatus() == null) {
                throw new IllegalArgumentException("Malformed order status event payload.");
            }
            LocalDateTime now = LocalDateTime.now();
            String msg = "Order " + event.orderReference() + " moved from "
                    + event.previousStatus() + " to " + event.newStatus() + ".";
            if (event.reason() != null && !event.reason().isBlank()) {
                msg += " Note: " + event.reason();
            }

            if (event.customerId() != null && !event.customerId().isBlank()) {
                repository.save(Notification.builder()
                        .type(NotificationType.ORDER_STATUS_UPDATED)
                        .notificationDate(now)
                        .recipientCustomerId(event.customerId())
                        .recipientRole("CUSTOMER")
                        .title("Order " + event.newStatus())
                        .message(msg)
                        .orderId(event.orderId())
                        .orderReference(event.orderReference())
                        .build());
            }

            ResolvedRecipient recipient = resolveCustomerRecipient(
                    event.customerId(),
                    event.customerEmail(),
                    event.customerFirstname(),
                    event.customerLastname()
            );
            if (!recipient.email().isBlank()) {
                emailService.sendOrderStatusEmail(
                        recipient.email(),
                        recipient.name(),
                        event.orderReference(),
                        event.previousStatus(),
                        event.newStatus(),
                        event.reason()
                );
            }
            log.info("Processed order status update orderRef={} -> {}", event.orderReference(), event.newStatus());
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private ResolvedRecipient resolveCustomerRecipient(
            String customerId,
            String rawEmail,
            String firstName,
            String lastName
    ) {
        String email = rawEmail != null ? rawEmail.trim() : "";
        String name = formatName(firstName, lastName);
        boolean placeholderName = "Customer".equals(name) || "V DigitaL SpacE Customer".equalsIgnoreCase(name);
        if ((email.isBlank() || placeholderName)
                && customerLookupClient != null
                && customerId != null
                && !customerId.isBlank()) {
            Optional<CustomerProfile> profile = customerLookupClient.findCustomerById(customerId);
            if (profile.isPresent()) {
                CustomerProfile cp = profile.get();
                if (email.isBlank() && cp.email() != null && !cp.email().isBlank()) {
                    email = cp.email().trim();
                }
                String resolvedName = formatName(cp.firstname(), cp.lastname());
                if (!"Customer".equals(resolvedName)) {
                    name = resolvedName;
                }
            }
        }
        return new ResolvedRecipient(email, name);
    }

    private record ResolvedRecipient(String email, String name) {}

    private boolean saveIfNotDuplicate(Notification notification) {
        String key = notification.getDedupeKey();
        if (key != null && !key.isBlank() && repository.existsByDedupeKey(key)) {
            return false;
        }
        try {
            repository.save(notification);
            return true;
        } catch (DuplicateKeyException ex) {
            log.info("Deduplicated concurrent notification insert key={}", key);
            return false;
        }
    }

    private String buildRefundDedupeKey(String status, Integer orderId, String refundRef, String role) {
        return status + ":" + (orderId != null ? orderId : "NA") + ":" + refundRef + ":" + role;
    }

    private String formatRefundDate(String rawDate, LocalDateTime fallback) {
        if (rawDate != null && !rawDate.isBlank()) {
            try {
                LocalDateTime parsed = LocalDateTime.parse(rawDate.trim());
                return EMAIL_DATE_FMT.format(parsed);
            } catch (Exception ignored) {
                return rawDate.trim();
            }
        }
        return EMAIL_DATE_FMT.format(fallback);
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "N/A";
    }

    private void bindCorrelationId(String cid) {
        if (cid != null && !cid.isBlank()) {
            MDC.put(CorrelationIdFilter.MDC_KEY, cid);
        }
    }

    private String formatName(String first, String last) {
        String f = first != null ? first.trim() : "";
        String l = last != null ? last.trim() : "";
        String full = (f + " " + l).trim();
        return full.isEmpty() ? "Customer" : full;
    }
}
