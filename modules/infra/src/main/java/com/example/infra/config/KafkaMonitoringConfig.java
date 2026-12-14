package com.example.infra.config;

import org.apache.kafka.clients.admin.Admin;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "notification.kafka.lag", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaMonitoringConfig {

    @Bean(destroyMethod = "close")
    public Admin notificationLagAdminClient(KafkaProperties kafkaProperties) {
        return Admin.create(kafkaProperties.buildAdminProperties());
    }
}
