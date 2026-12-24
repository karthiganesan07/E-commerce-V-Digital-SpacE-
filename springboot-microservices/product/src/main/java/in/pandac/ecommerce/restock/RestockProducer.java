package in.pandac.ecommerce.restock;

import in.pandac.ecommerce.config.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import static org.springframework.kafka.support.KafkaHeaders.TOPIC;

@Service
@RequiredArgsConstructor
@Slf4j
public class RestockProducer {

    public static final String RESTOCK_TOPIC = "restock-topic";

    private final KafkaTemplate<String, RestockNotificationEvent> kafkaTemplate;

    public void sendRestockEvent(RestockNotificationEvent event) {
        if (event == null) {
            return;
        }
        log.info("Publishing restock event subscriptionId={} productId={} customerId={}",
                event.subscriptionId(), event.productId(), event.customerId());
        var builder = MessageBuilder
                .withPayload(event)
                .setHeader(TOPIC, RESTOCK_TOPIC);
        String cid = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (cid != null && !cid.isBlank()) {
            builder.setHeader(CorrelationIdFilter.HEADER, cid);
        }
        kafkaTemplate.send(builder.build());
    }

    @Configuration
    public static class KafkaProductTopicConfig {
        @Bean
        public NewTopic restockTopic() {
            return TopicBuilder.name(RESTOCK_TOPIC).build();
        }
    }
}
