package com.example.api.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.domain.notification.application.NotificationCursor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NotificationCursorCodecTest {

    private final NotificationCursorCodec cursorCodec = new NotificationCursorCodec();

    @Test
    void cursor를_URL_safe_Base64로_인코딩하고_복원한다() {
        NotificationCursor cursor = new NotificationCursor(
                LocalDate.of(2026, 11, 30),
                LocalDateTime.of(2026, 11, 29, 10, 0),
                10L
        );

        String encoded = cursorCodec.encode(cursor);

        assertThat(cursorCodec.decode(encoded)).isEqualTo(cursor);
    }

    @Test
    void 잘못된_cursor는_거부한다() {
        assertThatThrownBy(() -> cursorCodec.decode("invalid-cursor"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("cursor 형식이 올바르지 않습니다.");
    }
}
