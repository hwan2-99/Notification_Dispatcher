-- Offset과 Cursor 페이지네이션을 같은 데이터와 페이지 위치에서 비교합니다.
DROP DATABASE IF EXISTS notification_history_pagination_benchmark;
CREATE DATABASE notification_history_pagination_benchmark CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE notification_history_pagination_benchmark;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    request_id VARCHAR(100) NOT NULL,
    requester_id VARCHAR(100) NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notifications_request_id (request_id)
);

SET SESSION cte_max_recursion_depth = 500001;

-- 총 500,000건 중 비교 대상 요청자에게 300,000건을 배정합니다.
-- requested_at을 고유하게 만들어 Offset과 Cursor가 정확히 같은 페이지를 읽게 합니다.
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
        WHEN sequence_number < 300000 THEN 'benchmark-requester'
        ELSE CONCAT('requester-', MOD(sequence_number, 1000))
    END,
    TIMESTAMP('2026-11-30 23:59:59') - INTERVAL sequence_number SECOND,
    CASE MOD(sequence_number, 4)
        WHEN 0 THEN 'SENT'
        WHEN 1 THEN 'PENDING'
        WHEN 2 THEN 'FAILED'
        ELSE 'RETRY_WAIT'
    END
FROM sequence_numbers;

ANALYZE TABLE notifications;

-- 10,001번째 페이지(페이지 크기 20)의 시작점을 Cursor로 저장합니다.
SELECT requested_at, id
INTO @cursor_requested_at, @cursor_id
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 199999;

SELECT 'BEFORE_INDEX_OFFSET_DEEP_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20 OFFSET 200000;

SELECT 'BEFORE_INDEX_CURSOR_DEEP_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at
      OR (requested_at = @cursor_requested_at AND id < @cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;

CREATE INDEX idx_notifications_requester_requested_id
    ON notifications (requester_id, requested_at, id);
ANALYZE TABLE notifications;

-- 인덱스 적용 후 페이지 깊이에 따른 Offset과 Cursor의 작업량을 비교합니다.
SELECT 'AFTER_INDEX_OFFSET_FIRST_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT requested_at, id
INTO @cursor_requested_at_10000, @cursor_id_10000
FROM notifications
WHERE requester_id = 'benchmark-requester'
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 9999;

SELECT 'AFTER_INDEX_OFFSET_10000' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20 OFFSET 10000;

SELECT 'AFTER_INDEX_CURSOR_10000' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at_10000
      OR (requested_at = @cursor_requested_at_10000 AND id < @cursor_id_10000)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;

SELECT requested_at, id
INTO @cursor_requested_at_100000, @cursor_id_100000
FROM notifications
WHERE requester_id = 'benchmark-requester'
ORDER BY requested_at DESC, id DESC
LIMIT 1 OFFSET 99999;

SELECT 'AFTER_INDEX_OFFSET_100000' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20 OFFSET 100000;

SELECT 'AFTER_INDEX_CURSOR_100000' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at_100000
      OR (requested_at = @cursor_requested_at_100000 AND id < @cursor_id_100000)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;

-- 두 방식이 같은 페이지를 반환하는지 확인합니다.
SELECT method, GROUP_CONCAT(id ORDER BY requested_at DESC, id DESC) AS result_ids
FROM (
    SELECT 'OFFSET' AS method, id, requested_at
    FROM notifications
    WHERE requester_id = 'benchmark-requester'
      AND requested_at >= '2026-11-24 00:00:00'
      AND requested_at < '2026-12-01 00:00:00'
    ORDER BY requested_at DESC, id DESC
    LIMIT 20 OFFSET 200000
) offset_page
GROUP BY method
UNION ALL
SELECT method, GROUP_CONCAT(id ORDER BY requested_at DESC, id DESC) AS result_ids
FROM (
    SELECT 'CURSOR' AS method, id, requested_at
    FROM notifications
    WHERE requester_id = 'benchmark-requester'
      AND requested_at >= '2026-11-24 00:00:00'
      AND requested_at < '2026-12-01 00:00:00'
      AND (
          requested_at < @cursor_requested_at
          OR (requested_at = @cursor_requested_at AND id < @cursor_id)
      )
    ORDER BY requested_at DESC, id DESC
    LIMIT 20
) cursor_page
GROUP BY method;

SELECT 'AFTER_INDEX_OFFSET_DEEP_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
ORDER BY requested_at DESC, id DESC
LIMIT 20 OFFSET 200000;

SELECT 'AFTER_INDEX_CURSOR_DEEP_PAGE' AS phase;
EXPLAIN ANALYZE
SELECT id, request_id, requester_id, requested_at, status
FROM notifications
WHERE requester_id = 'benchmark-requester'
  AND requested_at >= '2026-11-24 00:00:00'
  AND requested_at < '2026-12-01 00:00:00'
  AND (
      requested_at < @cursor_requested_at
      OR (requested_at = @cursor_requested_at AND id < @cursor_id)
  )
ORDER BY requested_at DESC, id DESC
LIMIT 20;
