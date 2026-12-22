package in.pandac.ecommerce.notification;

import in.pandac.ecommerce.configuration.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import static org.springframework.kafka.support.KafkaHeaders.TOPIC;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationProducer {

    private final KafkaTemplate<String, PaymentNotificationRequest> kafkaTemplate;

    public void sendNotification(PaymentNotificationRequest request) {
        log.info("Sending payment notification orderRef={} status={}", request.orderReference(), request.paymentStatus());
        MessageBuilder<PaymentNotificationRequest> builder = MessageBuilder
                .withPayload(request)
                .setHeader(TOPIC, "payment-topic");
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null && !correlationId.isBlank()) {
            builder.setHeader(CorrelationIdFilter.HEADER, correlationId);
        }
        Message<PaymentNotificationRequest> message = builder.build();
        kafkaTemplate.send(message);
    }
}
