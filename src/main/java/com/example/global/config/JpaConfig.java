package com.example.global.config;

import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration
@EnableJpaAuditing
@EntityScan(basePackages = "com.example.domain.notification.entity")
@EnableJpaRepositories(basePackages = "com.example.domain.notification.repository")
public class JpaConfig {
}
