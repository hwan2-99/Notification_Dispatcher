package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.event.NotificationEvent;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationRetryDispatchService {

    private final NotificationRepository notificationRepository;
    private final NotificationEventPublisher eventPublisher;

    @Transactional
    public int dispatch(int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize는 0보다 커야 합니다.");
        }

        LocalDateTime currentTime = LocalDateTime.now();
        List<String> requestIds = notificationRepository.findDueServerDirectedRetryRequestIds(currentTime, batchSize);
        int dispatchedCount = 0;
        for (String requestId : requestIds) {
            if (notificationRepository.prepareServerDirectedRetryForDispatch(requestId, currentTime)) {
                eventPublisher.publish(new NotificationEvent(requestId));
                dispatchedCount++;
            }
        }
        return dispatchedCount;
    }
}
