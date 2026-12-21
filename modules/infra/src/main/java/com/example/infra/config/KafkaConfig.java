package com.example.infra.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    public static final String NOTIFICATION_REQUESTED_TOPIC = "notification.requested.v1";
    public static final String FAILURE_ANALYSIS_REQUESTED_TOPIC = "notification.failure-analysis.requested.v1";
    public static final String FAILURE_ANALYSIS_COMPLETED_TOPIC = "notification.failure-analysis.completed.v1";
    private final int partitions;

    public KafkaConfig(@Value("${notification.kafka.partitions:3}") int partitions) {
        if (partitions < 1) {
            throw new IllegalArgumentException("Kafka 알림 토픽 파티션 수는 1 이상이어야 합니다.");
        }
        this.partitions = partitions;
    }

    @Bean
    public NewTopic notificationRequestedTopic() {
        return TopicBuilder.name(NOTIFICATION_REQUESTED_TOPIC).partitions(partitions).replicas(1).build();
    }

    @Bean
    public NewTopic failureAnalysisRequestedTopic() {
        return TopicBuilder.name(FAILURE_ANALYSIS_REQUESTED_TOPIC).partitions(partitions).replicas(1).build();
    }

    @Bean
    public NewTopic failureAnalysisCompletedTopic() {
        return TopicBuilder.name(FAILURE_ANALYSIS_COMPLETED_TOPIC).partitions(partitions).replicas(1).build();
    }
}
