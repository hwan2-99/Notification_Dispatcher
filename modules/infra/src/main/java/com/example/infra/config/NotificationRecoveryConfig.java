package com.example.infra.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({
        NotificationRecoveryProperties.class,
        NotificationRetryDispatchProperties.class,
        NotificationRetentionProperties.class,
        NotificationProviderLimitProperties.class,
        NotificationKafkaLagProperties.class
})
public class NotificationRecoveryConfig {
}
