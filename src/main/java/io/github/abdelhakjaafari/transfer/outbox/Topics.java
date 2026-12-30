package io.github.abdelhakjaafari.transfer.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
public class Topics {

    public static final String TRANSFERS = "transfers.completed";

    @Bean
    NewTopic transfersTopic() {
        return TopicBuilder.name(TRANSFERS).partitions(3).replicas(1).build();
    }
}
