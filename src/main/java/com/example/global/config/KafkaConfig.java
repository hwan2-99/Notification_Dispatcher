package com.example.global.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    public static final String NOTIFICATION_REQUESTED_TOPIC = "notification.requested.v1";

    @Bean
    public NewTopic notificationRequestedTopic() {
        return TopicBuilder.name(NOTIFICATION_REQUESTED_TOPIC).partitions(3).replicas(1).build();
    }
}
