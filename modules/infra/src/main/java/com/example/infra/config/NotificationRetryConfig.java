package com.example.infra.config;

import com.example.domain.notification.application.NotificationRetryPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(NotificationRetryProperties.class)
public class NotificationRetryConfig {

    @Bean
    public NotificationRetryPolicy notificationRetryPolicy(NotificationRetryProperties properties) {
        return new NotificationRetryPolicy(properties.maxCount(), properties.delays());
    }
}
