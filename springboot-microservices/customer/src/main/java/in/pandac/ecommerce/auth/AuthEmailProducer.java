package in.pandac.ecommerce.auth;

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
public class AuthEmailProducer {

    private final KafkaTemplate<String, AuthEmailEvent> kafkaTemplate;

    public void sendAuthEmail(AuthEmailEvent event) {
        if (event == null) {
            return;
        }
        // Never log raw reset/verification tokens or actionUrl containing tokens
        log.info("Dispatching auth email eventType={} customerId={} eventId={}",
                event.eventType(), event.customerId(), event.eventId());
        MessageBuilder<AuthEmailEvent> builder = MessageBuilder
                .withPayload(event)
                .setHeader(TOPIC, KafkaCustomerTopicConfig.AUTH_EMAIL_TOPIC);
        String cid = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (cid != null && !cid.isBlank()) {
            builder.setHeader(CorrelationIdFilter.HEADER, cid);
        }
        Message<AuthEmailEvent> msg = builder.build();
        kafkaTemplate.send(msg);
    }
}
