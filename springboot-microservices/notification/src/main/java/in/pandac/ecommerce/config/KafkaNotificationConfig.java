package in.pandac.ecommerce.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.ExponentialBackOff;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
@Slf4j
public class KafkaNotificationConfig {

    @Bean
    public NewTopic orderDltTopic() {
        return TopicBuilder.name("order-topic.DLT").build();
    }

    @Bean
    public NewTopic paymentDltTopic() {
        return TopicBuilder.name("payment-topic.DLT").build();
    }

    @Bean
    public NewTopic orderStatusDltTopic() {
        return TopicBuilder.name("order-status-topic.DLT").build();
    }

    @Bean
    public KafkaTemplate<Object, Object> dltKafkaTemplate(
            @Value("${spring.kafka.consumer.bootstrap-servers:${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}}") String bootstrapServers
    ) {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
        delegates.put(byte[].class, new ByteArraySerializer());
        delegates.put(String.class, new StringSerializer());
        delegates.put(Object.class, new JsonSerializer<>());

        var valueSerializer = new DelegatingByTypeSerializer(delegates);
        var keySerializer = new DelegatingByTypeSerializer(delegates);
        var factory = new DefaultKafkaProducerFactory<Object, Object>(
                props,
                keySerializer,
                valueSerializer
        );
        return new KafkaTemplate<>(factory);
    }

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<Object, Object> dltKafkaTemplate) {
        return new DeadLetterPublishingRecoverer(dltKafkaTemplate, (record, ex) -> {
            log.warn("Routing failed Kafka message topic={} partition={} offset={} to {}.DLT due to {}",
                    record.topic(), record.partition(), record.offset(), record.topic(), ex.getMessage());
            return new TopicPartition(record.topic() + ".DLT", record.partition());
        });
    }

    @Bean
    public CommonErrorHandler kafkaErrorHandler(DeadLetterPublishingRecoverer recoverer) {
        ExponentialBackOff backOff = new ExponentialBackOff(400L, 2.0);
        backOff.setMaxElapsedTime(1500L);
        return new DefaultErrorHandler(recoverer, backOff);
    }
}
