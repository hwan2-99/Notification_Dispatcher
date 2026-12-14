#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCENARIO="${1:-unique-registration}"
SCRIPT_FILE="${SCRIPT_DIR}/${SCENARIO}.js"
K6_IMAGE="grafana/k6:2.4.0"

if [[ ! -f "${SCRIPT_FILE}" ]]; then
  echo "Unknown scenario: ${SCENARIO}" >&2
  echo "Available scenarios: unique-registration, idempotency, delivery" >&2
  exit 1
fi

RESULTS_DIR="${SCRIPT_DIR}/results"
mkdir -p "${RESULTS_DIR}"
RESULT_FILE="${RESULTS_DIR}/${SCENARIO}-$(date +%Y%m%d-%H%M%S).json"

if command -v k6 >/dev/null 2>&1; then
  BASE_URL="${BASE_URL:-http://localhost:8080}" \
    k6 run --summary-export "${RESULT_FILE}" "${SCRIPT_FILE}"
  exit 0
fi

DOCKER_ENV_ARGS=()
for name in RATE DURATION PRE_ALLOCATED_VUS MAX_VUS P95_MS VUS ITERATIONS ITERATIONS_PER_VU POLL_INTERVAL MAX_WAIT_SECONDS MAX_DURATION RUN_ID REQUESTER_ID TOTAL_REQUESTS; do
  if [[ -n "${!name:-}" ]]; then
    DOCKER_ENV_ARGS+=(--env "${name}=${!name}")
  fi
done

docker run --rm \
  --add-host host.docker.internal:host-gateway \
  --env "BASE_URL=${BASE_URL:-http://host.docker.internal:8080}" \
  "${DOCKER_ENV_ARGS[@]}" \
  --volume "${SCRIPT_DIR}:/scripts:ro" \
  --volume "${RESULTS_DIR}:/results" \
  "${K6_IMAGE}" run \
  --summary-export "/results/$(basename "${RESULT_FILE}")" \
  "/scripts/${SCENARIO}.js"
