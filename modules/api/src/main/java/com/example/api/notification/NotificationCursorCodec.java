package com.example.api.notification;

import com.example.domain.notification.application.NotificationCursor;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import org.springframework.stereotype.Component;

@Component
public class NotificationCursorCodec {

    private static final String VERSION = "v1";

    public String encode(NotificationCursor cursor) {
        if (cursor == null) {
            return null;
        }
        String value = String.join(
                "|",
                VERSION,
                cursor.baseDate().toString(),
                cursor.lastRequestedAt().toString(),
                cursor.lastId().toString()
        );
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public NotificationCursor decode(String encodedCursor) {
        if (encodedCursor == null || encodedCursor.isBlank()) {
            return null;
        }
        try {
            String value = new String(Base64.getUrlDecoder().decode(encodedCursor), StandardCharsets.UTF_8);
            String[] parts = value.split("\\|", -1);
            if (parts.length != 4 || !VERSION.equals(parts[0])) {
                throw new IllegalArgumentException("지원하지 않는 cursor입니다.");
            }
            return new NotificationCursor(
                    LocalDate.parse(parts[1]),
                    LocalDateTime.parse(parts[2]),
                    Long.parseLong(parts[3])
            );
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("cursor 형식이 올바르지 않습니다.", exception);
        }
    }
}
