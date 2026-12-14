-- 발송 결과 필터별 조회 성능과 인덱스 선택을 비교합니다.
DROP DATABASE IF EXISTS notification_history_status_filter_benchmark;
CREATE DATABASE notification_history_status_filter_benchmark CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE notification_history_status_filter_benchmark;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    request_id VARCHAR(100) NOT NULL,
    requester_id VARCHAR(100) NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notifications_request_id (request_id),
    KEY idx_notifications_status_requested_at (status, requested_at),
    KEY idx_notifications_requester_requested_id (requester_id, requested_at, id)
);

SET SESSION cte_max_recursion_depth = 500001;

-- 전체 500,000건 중 대상 요청자에게 300,000건을 시간축에 고르게 섞어 배정합니다.
-- 대상 요청자의 상태 비율은 성공 95%, 처리 중 4%, 실패 0.8%, 결과 불명 0.2%입니다.
INSERT INTO notifications (request_id, requester_id, requested_at, status)
WITH RECURSIVE sequence_numbers AS (
    SELECT 0 AS sequence_number
    UNION ALL
    SELECT sequence_number + 1
    FROM sequence_numbers
    WHERE sequence_number < 499999
)
SELECT
    CONCAT('request-', sequence_number),
    CASE
        WHEN MOD(sequence_number, 5) < 3 THEN 'benchmark-requester'
        ELSE CONCAT('requester-', MOD(FLOOR(sequence_number / 5), 1000))
    END,
    TIMESTAMP('2026-11-30 23:59:59') - INTERVAL sequence_number SECOND,
    CASE
        WHEN MOD(FLOOR(sequence_number / 5) * 7919, 100000) < 95000 THEN 'SENT'
        WHEN MOD(FLOOR(sequence_number / 5) * 7919, 100000) < 98000 THEN 'PENDING'
        WHEN MOD(FLOOR(sequence_number / 5) * 7919, 100000) < 99000 THEN 'RETRY_WAIT'
        WHEN MOD(FLOOR(sequence_number / 5) * 7919, 100000) < 99600 THEN 'FAILED'
        WHEN MOD(FLOOR(sequence_number / 5) * 7919, 100000) < 99800 THEN 'DEAD'
        ELSE 'DELIVERY_UNKNOWN'
    END
FROM sequence_numbers;

ANALYZE TABLE notifications;

SELECT status, COUNT(*) AS notification_count
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
GROUP BY status
ORDER BY notification_count DESC;

SELECT 'CURRENT_INDEX_ALL' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURRENT_INDEX_SUCCESS' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('SENT')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURRENT_INDEX_PENDING' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURRENT_INDEX_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('FAILED', 'DEAD')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURRENT_INDEX_UNKNOWN' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('DELIVERY_UNKNOWN')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

-- 선택적인 상태 필터를 요청자 조건과 함께 좁히는 대안 인덱스입니다.
CREATE INDEX idx_notifications_requester_status_requested_id
    ON notifications (requester_id, status, requested_at, id);
ANALYZE TABLE notifications;

SELECT 'FILTER_INDEX_ALL' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'FILTER_INDEX_SUCCESS' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('SENT')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'FILTER_INDEX_PENDING' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'FILTER_INDEX_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('FAILED', 'DEAD')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'FILTER_INDEX_UNKNOWN' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('DELIVERY_UNKNOWN')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

-- 여러 내부 상태를 상태별로 최대 20건씩 읽은 뒤 합치는 방식을 비교합니다.
SELECT 'UNION_INDEX_PENDING' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM (
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'PENDING'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'PROCESSING'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'RETRY_WAIT'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
) pending_notifications
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'UNION_INDEX_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM (
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'FAILED'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'DEAD'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
) failed_notifications
ORDER BY requested_at DESC, id DESC
LIMIT 20;

-- 첫 페이지의 마지막 값을 Cursor로 사용해 다음 페이지도 비교합니다.
SELECT requested_at, id
INTO @pending_cursor_requested_at, @pending_cursor_id
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 19;

SELECT requested_at, id
INTO @failure_cursor_requested_at, @failure_cursor_id
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('FAILED', 'DEAD')
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 19;

SELECT 'CURSOR_CURRENT_PENDING' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications FORCE INDEX (idx_notifications_requester_requested_id)
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')
  AND (
      requested_at < @pending_cursor_requested_at
      OR (requested_at = @pending_cursor_requested_at AND id < @pending_cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURSOR_UNION_PENDING' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM (
    (SELECT id, request_id, requester_id, requested_at, status FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'PENDING'
       AND (requested_at < @pending_cursor_requested_at OR (requested_at = @pending_cursor_requested_at AND id < @pending_cursor_id))
     ORDER BY requested_at DESC, id DESC LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'PROCESSING'
       AND (requested_at < @pending_cursor_requested_at OR (requested_at = @pending_cursor_requested_at AND id < @pending_cursor_id))
     ORDER BY requested_at DESC, id DESC LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'RETRY_WAIT'
       AND (requested_at < @pending_cursor_requested_at OR (requested_at = @pending_cursor_requested_at AND id < @pending_cursor_id))
     ORDER BY requested_at DESC, id DESC LIMIT 20)
) pending_notifications
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURSOR_CURRENT_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications FORCE INDEX (idx_notifications_requester_requested_id)
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('FAILED', 'DEAD')
  AND (
      requested_at < @failure_cursor_requested_at
      OR (requested_at = @failure_cursor_requested_at AND id < @failure_cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'CURSOR_UNION_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM (
    (SELECT id, request_id, requester_id, requested_at, status FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'FAILED'
       AND (requested_at < @failure_cursor_requested_at OR (requested_at = @failure_cursor_requested_at AND id < @failure_cursor_id))
     ORDER BY requested_at DESC, id DESC LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'DEAD'
       AND (requested_at < @failure_cursor_requested_at OR (requested_at = @failure_cursor_requested_at AND id < @failure_cursor_id))
     ORDER BY requested_at DESC, id DESC LIMIT 20)
) failed_notifications
ORDER BY requested_at DESC, id DESC
LIMIT 20;

-- 희소 상태가 더 적은 경우 현재 인덱스와 UNION 방식의 확장성을 비교합니다.
DROP INDEX idx_notifications_requester_status_requested_id ON notifications;

UPDATE notifications
SET status = CASE
    WHEN MOD(id * 7919, 100000) < 95890 THEN 'SENT'
    WHEN MOD(id * 7919, 100000) < 98890 THEN 'PENDING'
    WHEN MOD(id * 7919, 100000) < 99890 THEN 'RETRY_WAIT'
    WHEN MOD(id * 7919, 100000) < 99970 THEN 'FAILED'
    WHEN MOD(id * 7919, 100000) < 99990 THEN 'DEAD'
    ELSE 'DELIVERY_UNKNOWN'
END;

ANALYZE TABLE notifications;

SELECT status, COUNT(*) AS notification_count
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
GROUP BY status
ORDER BY notification_count DESC;

SELECT 'RARE_CURRENT_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status IN ('FAILED', 'DEAD')
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'RARE_CURRENT_UNKNOWN' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status = 'DELIVERY_UNKNOWN'
ORDER BY requested_at DESC, id DESC
LIMIT 20;

CREATE INDEX idx_notifications_requester_status_requested_id
    ON notifications (requester_id, status, requested_at, id);
ANALYZE TABLE notifications;

SELECT 'RARE_UNION_FAILURE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM (
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'FAILED'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
    UNION ALL
    (SELECT id, request_id, requester_id, requested_at, status
     FROM notifications
     WHERE requester_id = 'benchmark-requester'
       AND requested_at >= '2026-11-24 00:00:00'
       AND requested_at < '2026-12-01 00:00:00'
       AND status = 'DEAD'
     ORDER BY requested_at DESC, id DESC
     LIMIT 20)
) failed_notifications
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT 'RARE_FILTER_INDEX_UNKNOWN' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND status = 'DELIVERY_UNKNOWN'
ORDER BY requested_at DESC, id DESC
LIMIT 20;
