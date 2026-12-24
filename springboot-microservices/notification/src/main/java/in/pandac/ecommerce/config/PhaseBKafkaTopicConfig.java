package in.pandac.ecommerce.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class PhaseBKafkaTopicConfig {

    @Bean
    public NewTopic authEmailTopic() {
        return TopicBuilder.name("auth-email-topic").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic authEmailDltTopic() {
        return TopicBuilder.name("auth-email-topic.DLT").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic restockTopic() {
        return TopicBuilder.name("restock-topic").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic restockDltTopic() {
        return TopicBuilder.name("restock-topic.DLT").partitions(1).replicas(1).build();
    }
}
