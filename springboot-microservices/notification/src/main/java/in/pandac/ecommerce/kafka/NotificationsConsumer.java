package in.pandac.ecommerce.kafka;

import in.pandac.ecommerce.config.CorrelationIdFilter;
import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.kafka.order.OrderConfirmation;
import in.pandac.ecommerce.kafka.order.OrderStatusEvent;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationsConsumer {

    private final NotificationRepository repository;
    private final EmailService emailService;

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
            String customerName = formatName(confirmation.customerFirstname(), confirmation.customerLastname());
            LocalDateTime now = LocalDateTime.now();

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
                    message = "Refund of ₹" + confirmation.amount() + " for order " + confirmation.orderReference() + " was processed.";
                }
                default -> {
                    type = NotificationType.PAYMENT_CONFIRMATION;
                    title = "Payment Confirmed";
                    message = "Payment of ₹" + confirmation.amount() + " for order " + confirmation.orderReference() + " succeeded.";
                }
            }

            if (confirmation.customerId() != null && !confirmation.customerId().isBlank()) {
                repository.save(Notification.builder()
                        .type(type)
                        .notificationDate(now)
                        .recipientCustomerId(confirmation.customerId())
                        .recipientRole("CUSTOMER")
                        .title(title)
                        .message(message)
                        .orderId(confirmation.orderId())
                        .orderReference(confirmation.orderReference())
                        .paymentConfirmation(confirmation)
                        .build());
            }

            if ("FAILED".equals(status) || "REFUNDED".equals(status) || "REFUND_FAILED".equals(status)) {
                repository.save(Notification.builder()
                        .type(type)
                        .notificationDate(now)
                        .recipientRole("ADMIN")
                        .title(title + " (" + confirmation.orderReference() + ")")
                        .message(message)
                        .orderId(confirmation.orderId())
                        .orderReference(confirmation.orderReference())
                        .paymentConfirmation(confirmation)
                        .build());
            }

            if (confirmation.customerEmail() != null && !confirmation.customerEmail().isBlank()) {
                if ("FAILED".equals(status)) {
                    emailService.sendPaymentFailureEmail(
                            confirmation.customerEmail(),
                            customerName,
                            confirmation.amount(),
                            confirmation.orderReference(),
                            confirmation.failureReason()
                    );
                } else if ("SUCCEEDED".equals(status)) {
                    emailService.sendPaymentSuccessEmail(
                            confirmation.customerEmail(),
                            customerName,
                            confirmation.amount(),
                            confirmation.orderReference()
                    );
                }
            }
            log.info("Processed payment notification orderRef={} status={}", confirmation.orderReference(), status);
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
            String customerName = orderConfirmation.customer() != null
                    ? formatName(orderConfirmation.customer().firstname(), orderConfirmation.customer().lastname())
                    : "Customer";
            String msg = "Order " + orderConfirmation.orderReference()
                    + " totaling $" + orderConfirmation.totalAmount() + " has been confirmed.";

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
                            + " ($" + orderConfirmation.totalAmount() + ").")
                    .orderId(orderConfirmation.orderId())
                    .orderReference(orderConfirmation.orderReference())
                    .orderConfirmation(orderConfirmation)
                    .build());

            if (orderConfirmation.customer() != null && orderConfirmation.customer().email() != null) {
                emailService.sendOrderSuccessEmail(
                        orderConfirmation.customer().email(),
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

            if (event.customerEmail() != null && !event.customerEmail().isBlank()) {
                emailService.sendOrderStatusEmail(
                        event.customerEmail(),
                        formatName(event.customerFirstname(), event.customerLastname()),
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
