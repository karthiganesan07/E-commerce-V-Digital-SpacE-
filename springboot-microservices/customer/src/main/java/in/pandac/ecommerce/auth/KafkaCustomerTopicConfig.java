package in.pandac.ecommerce.auth;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaCustomerTopicConfig {

    public static final String AUTH_EMAIL_TOPIC = "auth-email-topic";

    @Bean
    public NewTopic authEmailTopic() {
        return TopicBuilder.name(AUTH_EMAIL_TOPIC).build();
    }
}
