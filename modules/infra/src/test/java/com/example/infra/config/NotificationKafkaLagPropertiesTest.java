package com.example.infra.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class NotificationKafkaLagPropertiesTest {

    @Test
    void 위험_임계치는_경고_임계치보다_커야_한다() {
        assertThatThrownBy(() -> new NotificationKafkaLagProperties(100, 100, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 조회_제한시간은_0보다_커야_한다() {
        assertThatThrownBy(() -> new NotificationKafkaLagProperties(100, 200, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
