package com.example.infra.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class NotificationProviderLimitPropertiesTest {

    @Test
    void 초당_호출량은_1_이상이어야_한다() {
        assertThatThrownBy(() -> new NotificationProviderLimitProperties(0, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 동시_호출량은_1_이상이어야_한다() {
        assertThatThrownBy(() -> new NotificationProviderLimitProperties(1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
