package in.pandac.ecommerce.kafka;

import in.pandac.ecommerce.config.CorrelationIdFilter;
import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.kafka.auth.AuthEmailEvent;
import in.pandac.ecommerce.kafka.restock.RestockNotificationEvent;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@Slf4j
public class PhaseBNotificationsConsumer {

    private final NotificationRepository repository;
    private final EmailService emailService;
    private final String frontendBaseUrl;

    public PhaseBNotificationsConsumer(NotificationRepository repository, EmailService emailService) {
        this(repository, emailService, "http://localhost:5174");
    }

    @Autowired
    public PhaseBNotificationsConsumer(
            NotificationRepository repository,
            EmailService emailService,
            @Value("${application.frontend.base-url:http://localhost:5174}") String frontendBaseUrl
    ) {
        this.repository = repository;
        this.emailService = emailService;
        this.frontendBaseUrl = frontendBaseUrl != null ? frontendBaseUrl.replaceAll("/+$", "") : "http://localhost:5174";
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = ".DLT",
            autoCreateTopics = "true"
    )
    @KafkaListener(topics = "auth-email-topic", groupId = "authEmailGroup")
    public void consumeAuthEmailEvent(
            AuthEmailEvent event,
            @Header(value = CorrelationIdFilter.HEADER, required = false) String correlationId
    ) {
        bindCorrelationId(correlationId);
        if (event == null || event.eventType() == null || event.email() == null || event.email().isBlank()) {
            throw new IllegalArgumentException("Malformed auth-email-topic payload");
        }
        log.info("Consuming auth email eventType={} eventId={} customerId={}",
                event.eventType(), event.eventId(), event.customerId());

        if ("PASSWORD_RESET".equalsIgnoreCase(event.eventType())) {
            emailService.sendPasswordResetEmail(
                    event.email(),
                    event.customerName(),
                    event.actionUrl(),
                    event.expiresMinutes()
            );
        } else if ("EMAIL_VERIFICATION".equalsIgnoreCase(event.eventType())) {
            emailService.sendEmailVerificationEmail(
                    event.email(),
                    event.customerName(),
                    event.actionUrl(),
                    event.expiresMinutes()
            );
        } else {
            log.warn("Ignored unknown auth email eventType={} eventId={}", event.eventType(), event.eventId());
        }
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = ".DLT",
            autoCreateTopics = "true"
    )
    @KafkaListener(topics = "restock-topic", groupId = "restockGroup")
    public void consumeRestockEvent(
            RestockNotificationEvent event,
            @Header(value = CorrelationIdFilter.HEADER, required = false) String correlationId
    ) {
        bindCorrelationId(correlationId);
        if (event == null || event.productId() == null || event.customerId() == null || event.customerId().isBlank()) {
            throw new IllegalArgumentException("Malformed restock-topic payload");
        }
        String dedupeKey = event.subscriptionId() != null
                ? "RESTOCK:" + event.subscriptionId() + ":" + event.productId() + ":" + (event.restockedAt() != null ? event.restockedAt() : "1")
                : "RESTOCK:" + event.customerId() + ":" + event.productId() + ":" + (event.restockedAt() != null ? event.restockedAt() : "1");

        if (repository.existsByDedupeKey(dedupeKey)) {
            log.info("Skipped duplicate restock notification dedupeKey={}", dedupeKey);
            return;
        }

        String productName = (event.productName() != null && !event.productName().isBlank())
                ? event.productName()
                : "Product #" + event.productId();
        int available = (int) Math.max(0, Math.floor(event.newQuantity()));
        Notification notification = Notification.builder()
                .type(NotificationType.RESTOCK_ALERT)
                .notificationDate(event.restockedAt() != null ? event.restockedAt() : LocalDateTime.now())
                .recipientCustomerId(event.customerId())
                .recipientRole("CUSTOMER")
                .dedupeKey(dedupeKey)
                .title("Back in Stock: " + productName)
                .message(productName + " is back in stock (" + available + " units available).")
                .build();

        try {
            repository.save(notification);
        } catch (DuplicateKeyException ex) {
            log.info("Concurrent restock notification already persisted dedupeKey={}", dedupeKey);
            return;
        }

        if (event.notifyEmail() && event.customerEmail() != null && !event.customerEmail().isBlank()) {
            String productUrl = frontendBaseUrl + "/products/" + event.productId();
            emailService.sendRestockAlertEmail(
                    event.customerEmail(),
                    productName,
                    event.productSku(),
                    event.unitPrice(),
                    event.newQuantity(),
                    productUrl
            );
        }
    }

    private void bindCorrelationId(String correlationId) {
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CorrelationIdFilter.MDC_KEY, correlationId);
        }
    }
}
