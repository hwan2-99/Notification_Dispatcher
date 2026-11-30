-- 조회 성능만 검증하는 격리된 데이터베이스를 다시 생성합니다.
DROP DATABASE IF EXISTS notification_history_explain;
CREATE DATABASE notification_history_explain CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE notification_history_explain;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    request_id VARCHAR(100) NOT NULL,
    requester_id VARCHAR(100) NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notifications_request_id (request_id)
);

SET SESSION cte_max_recursion_depth = 100001;

INSERT INTO notifications (request_id, requester_id, requested_at, status)
WITH RECURSIVE sequence_numbers AS (
    SELECT 0 AS sequence_number
    UNION ALL
    SELECT sequence_number + 1
    FROM sequence_numbers
    WHERE sequence_number < 99999
)
SELECT
    CONCAT('request-', sequence_number),
    CONCAT('requester-', FLOOR(sequence_number / 1000)),
    TIMESTAMP('2026-11-30 23:59:59')
        - INTERVAL MOD(sequence_number, 60) DAY
        - INTERVAL MOD(sequence_number, 86400) SECOND,
    CASE MOD(sequence_number, 4)
        WHEN 0 THEN 'SENT'
        WHEN 1 THEN 'PENDING'
        WHEN 2 THEN 'FAILED'
        ELSE 'RETRY_WAIT'
    END
FROM sequence_numbers;

ANALYZE TABLE notifications;

SELECT requested_at, id
INTO @cursor_requested_at, @cursor_id
FROM notifications
WHERE requester_id = 'requester-42'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 20;

SELECT 'BEFORE_INDEX_FIRST_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'requester-42'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 21;

SELECT 'BEFORE_INDEX_CURSOR_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'requester-42'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at
      OR (requested_at = @cursor_requested_at AND id < @cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 21;

CREATE INDEX idx_notifications_requester_requested_id
    ON notifications (requester_id, requested_at, id);
ANALYZE TABLE notifications;

SELECT 'AFTER_INDEX_FIRST_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'requester-42'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 21;

SELECT 'AFTER_INDEX_CURSOR_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'requester-42'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at
      OR (requested_at = @cursor_requested_at AND id < @cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 21;
