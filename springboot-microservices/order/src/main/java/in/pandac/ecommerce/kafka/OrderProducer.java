package in.pandac.ecommerce.kafka;

import in.pandac.ecommerce.config.CorrelationIdFilter;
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
public class OrderProducer {

    private final KafkaTemplate<String, OrderConfirmation> kafkaTemplate;
    private final KafkaTemplate<String, OrderStatusEvent> statusKafkaTemplate;

    public void sendOrderConfirmation(OrderConfirmation orderConfirmation) {
        log.info("Sending order confirmation orderRef={}", orderConfirmation.orderReference());
        MessageBuilder<OrderConfirmation> builder = MessageBuilder
                .withPayload(orderConfirmation)
                .setHeader(TOPIC, "order-topic");
        attachCorrelationId(builder);
        Message<OrderConfirmation> message = builder.build();
        kafkaTemplate.send(message);
    }

    public void sendOrderStatusUpdate(OrderStatusEvent statusEvent) {
        log.info("Sending order status update orderRef={} {} -> {}",
                statusEvent.orderReference(), statusEvent.previousStatus(), statusEvent.newStatus());
        MessageBuilder<OrderStatusEvent> builder = MessageBuilder
                .withPayload(statusEvent)
                .setHeader(TOPIC, "order-status-topic");
        attachCorrelationId(builder);
        statusKafkaTemplate.send(builder.build());
    }

    private void attachCorrelationId(MessageBuilder<?> builder) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null && !correlationId.isBlank()) {
            builder.setHeader(CorrelationIdFilter.HEADER, correlationId);
        }
    }
}
