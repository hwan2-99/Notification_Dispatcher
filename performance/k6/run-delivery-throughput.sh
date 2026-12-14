#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"

RATE="${RATE:-200}"
DURATION="${DURATION:-30s}"
PRE_ALLOCATED_VUS="${PRE_ALLOCATED_VUS:-200}"
MAX_VUS="${MAX_VUS:-300}"
P95_MS="${P95_MS:-500}"
TOTAL_REQUESTS="${TOTAL_REQUESTS:-6000}"
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-300}"
POLL_INTERVAL_SECONDS="${POLL_INTERVAL_SECONDS:-2}"
RUN_ID="${RUN_ID:-delivery-$(date +%Y%m%d-%H%M%S)}"
MOCK_HEALTH_URL="${MOCK_HEALTH_URL:-http://localhost:8081/health}"
MOCK_METRICS_URL="${MOCK_METRICS_URL:-http://localhost:8081/metrics}"
MYSQL_SERVICE="${MYSQL_SERVICE:-mysql}"
MYSQL_DATABASE="${MYSQL_DATABASE:-notification_service}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-root}"

validate_positive_integer() {
  local name="$1"
  local value="$2"
  if [[ ! "${value}" =~ ^[1-9][0-9]*$ ]]; then
    echo "${name} must be a positive integer: ${value}" >&2
    exit 1
  fi
}

validate_positive_integer "RATE" "${RATE}"
validate_positive_integer "PRE_ALLOCATED_VUS" "${PRE_ALLOCATED_VUS}"
validate_positive_integer "MAX_VUS" "${MAX_VUS}"
validate_positive_integer "TOTAL_REQUESTS" "${TOTAL_REQUESTS}"
validate_positive_integer "MAX_WAIT_SECONDS" "${MAX_WAIT_SECONDS}"
validate_positive_integer "POLL_INTERVAL_SECONDS" "${POLL_INTERVAL_SECONDS}"

if [[ ! "${RUN_ID}" =~ ^[A-Za-z0-9-]+$ ]] || (( ${#RUN_ID} > 80 )); then
  echo "RUN_ID must contain only letters, numbers, and hyphens and be at most 80 characters." >&2
  exit 1
fi

compose() {
  docker compose --project-directory "${PROJECT_DIR}" -f "${PROJECT_DIR}/compose.yml" "$@"
}

mysql_query() {
  local sql="$1"
  compose exec -T \
    -e "MYSQL_PWD=${MYSQL_PASSWORD}" \
    "${MYSQL_SERVICE}" \
    mysql --batch --skip-column-names \
    --user="${MYSQL_USER}" \
    "${MYSQL_DATABASE}" \
    --execute="${sql}"
}

read_counts() {
  mysql_query "
    SELECT
      COUNT(*),
      COALESCE(SUM(status = 'SENT'), 0),
      COALESCE(SUM(status IN ('FAILED', 'DEAD')), 0),
      COALESCE(SUM(status = 'DELIVERY_UNKNOWN'), 0),
      COALESCE(SUM(status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')), 0)
    FROM notifications
    WHERE requester_id = '${RUN_ID}';
  "
}

read_mock_metrics() {
  curl --fail --silent --show-error "${MOCK_METRICS_URL}" | node -e '
    let input = "";
    process.stdin.on("data", (chunk) => input += chunk);
    process.stdin.on("end", () => {
      const metrics = JSON.parse(input);
      console.log(`${metrics.providerCallCount} ${metrics.uniqueDeliveryCount} ${metrics.idempotencyReplayCount}`);
    });
  '
}

if ! compose ps --status running "${MYSQL_SERVICE}" --quiet | grep -q .; then
  echo "MySQL service is not running. Start it with: docker compose up -d mysql" >&2
  exit 1
fi

mock_configuration="$(curl --fail --silent --show-error "${MOCK_HEALTH_URL}")" || {
  echo "Mock server is not healthy: ${MOCK_HEALTH_URL}" >&2
  exit 1
}
read -r initial_provider_calls initial_unique_deliveries initial_replays <<< "$(read_mock_metrics)"

existing_count="$(mysql_query "SELECT COUNT(*) FROM notifications WHERE requester_id = '${RUN_ID}';")"
if (( existing_count > 0 )); then
  echo "RUN_ID already has ${existing_count} notifications: ${RUN_ID}" >&2
  exit 1
fi

echo "Delivery throughput benchmark"
echo "runId=${RUN_ID} channel=EMAIL target=${TOTAL_REQUESTS} rate=${RATE}/s duration=${DURATION}"
echo "mock=${mock_configuration}"

set +e
RATE="${RATE}" \
DURATION="${DURATION}" \
PRE_ALLOCATED_VUS="${PRE_ALLOCATED_VUS}" \
MAX_VUS="${MAX_VUS}" \
P95_MS="${P95_MS}" \
TOTAL_REQUESTS="${TOTAL_REQUESTS}" \
RUN_ID="${RUN_ID}" \
REQUESTER_ID="${RUN_ID}" \
  "${SCRIPT_DIR}/run.sh" unique-registration
k6_exit_code=$?
set -e

read -r total sent failed unknown in_flight <<< "$(read_counts)"
if (( total == 0 )); then
  echo "No notifications were registered. k6 exit code=${k6_exit_code}" >&2
  exit 1
fi

echo "Waiting for terminal states: total=${total} sent=${sent} failed=${failed} unknown=${unknown} inFlight=${in_flight}"
wait_started_at=${SECONDS}
while (( in_flight > 0 && SECONDS - wait_started_at < MAX_WAIT_SECONDS )); do
  sleep "${POLL_INTERVAL_SECONDS}"
  read -r total sent failed unknown in_flight <<< "$(read_counts)"
  echo "delivery progress: sent=${sent}/${total} failed=${failed} unknown=${unknown} inFlight=${in_flight}"
done

echo
echo "Persisted delivery result"
mysql_query "
  SELECT 'registered', COUNT(*)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'sent', COALESCE(SUM(status = 'SENT'), 0)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'failed_or_dead', COALESCE(SUM(status IN ('FAILED', 'DEAD')), 0)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'delivery_unknown', COALESCE(SUM(status = 'DELIVERY_UNKNOWN'), 0)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'in_flight', COALESCE(SUM(status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')), 0)
  FROM notifications
  WHERE requester_id = '${RUN_ID}';
"

echo
echo "Delivery timing"
mysql_query "
  SELECT 'registration_window_seconds', ROUND(TIMESTAMPDIFF(MICROSECOND, MIN(requested_at), MAX(requested_at)) / 1000000, 3)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'batch_completion_seconds', ROUND(TIMESTAMPDIFF(MICROSECOND, MIN(requested_at), MAX(sent_at)) / 1000000, 3)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'backlog_drain_seconds', GREATEST(ROUND(TIMESTAMPDIFF(MICROSECOND, MAX(requested_at), MAX(sent_at)) / 1000000, 3), 0)
  FROM notifications
  WHERE requester_id = '${RUN_ID}'
  UNION ALL
  SELECT 'delivery_throughput_per_second', ROUND(
    SUM(status = 'SENT') /
    NULLIF(TIMESTAMPDIFF(MICROSECOND, MIN(requested_at), MAX(sent_at)) / 1000000, 0),
    3
  )
  FROM notifications
  WHERE requester_id = '${RUN_ID}';
"

echo
echo "End-to-end latency (requested_at -> sent_at)"
mysql_query "
  WITH ranked AS (
    SELECT
      TIMESTAMPDIFF(MICROSECOND, requested_at, sent_at) / 1000 AS latency_ms,
      ROW_NUMBER() OVER (ORDER BY TIMESTAMPDIFF(MICROSECOND, requested_at, sent_at)) AS position,
      COUNT(*) OVER () AS total_count
    FROM notifications
    WHERE requester_id = '${RUN_ID}'
      AND status = 'SENT'
  )
  SELECT 'p50_ms', ROUND(MAX(CASE WHEN position = CEIL(total_count * 0.50) THEN latency_ms END), 3) FROM ranked
  UNION ALL
  SELECT 'p95_ms', ROUND(MAX(CASE WHEN position = CEIL(total_count * 0.95) THEN latency_ms END), 3) FROM ranked
  UNION ALL
  SELECT 'p99_ms', ROUND(MAX(CASE WHEN position = CEIL(total_count * 0.99) THEN latency_ms END), 3) FROM ranked
  UNION ALL
  SELECT 'max_ms', ROUND(MAX(latency_ms), 3) FROM ranked;
"

read -r final_provider_calls final_unique_deliveries final_replays <<< "$(read_mock_metrics)"
echo
echo "Provider idempotency"
echo "provider_calls=$((final_provider_calls - initial_provider_calls))"
echo "unique_deliveries=$((final_unique_deliveries - initial_unique_deliveries))"
echo "idempotency_replays=$((final_replays - initial_replays))"

if (( in_flight > 0 )); then
  echo "Delivery did not finish within ${MAX_WAIT_SECONDS}s." >&2
  exit 1
fi
if (( final_unique_deliveries - initial_unique_deliveries != sent )); then
  echo "Provider unique delivery count does not match SENT count." >&2
  exit 1
fi
if (( k6_exit_code != 0 )); then
  echo "k6 registration thresholds failed with exit code ${k6_exit_code}." >&2
  exit "${k6_exit_code}"
fi
