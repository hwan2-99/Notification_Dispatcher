import http from 'k6/http';
import { check } from 'k6';
import { Rate, Trend } from 'k6/metrics';
import {
  baseUrl,
  jsonHeaders,
  notificationPayload,
  numberEnv,
  runId,
} from './common.js';

const unexpectedResponses = new Rate('idempotency_unexpected_responses');
const verificationFailures = new Rate('idempotency_verification_failures');
const requestDuration = new Trend('idempotency_request_duration', true);

const vus = numberEnv('VUS', 50);
const p95Millis = numberEnv('P95_MS', 500);

export const options = {
  scenarios: {
    same_request_id: {
      executor: 'per-vu-iterations',
      vus,
      iterations: numberEnv('ITERATIONS_PER_VU', 1),
      maxDuration: __ENV.MAX_DURATION || '30s',
    },
  },
  thresholds: {
    idempotency_unexpected_responses: ['rate<0.01'],
    idempotency_verification_failures: ['rate==0'],
    idempotency_request_duration: [`p(95)<${p95Millis}`],
  },
};

export function setup() {
  const id = `${runId('duplicate')}-same-request`.slice(0, 100);
  return { id, payload: notificationPayload(id) };
}

export default function (data) {
  const response = http.post(
    `${baseUrl}/notifications`,
    data.payload,
    {
      ...jsonHeaders,
      tags: { operation: 'register-duplicate' },
      responseCallback: http.expectedStatuses(202, 409),
    },
  );

  const expected = check(response, {
    'duplicate request is accepted or blocked in-flight': (result) => result.status === 202 || result.status === 409,
    'duplicate request has no server error': (result) => result.status < 500,
  });

  unexpectedResponses.add(!expected);
  requestDuration.add(response.timings.duration);
}

export function teardown(data) {
  const response = http.get(`${baseUrl}/notifications/requests/${data.id}`, {
    tags: { operation: 'verify-duplicate-result' },
  });

  const verified = check(response, {
    'one notification result remains queryable': (result) => result.status === 200,
    'stored result keeps requestId': (result) => result.json('data.requestId') === data.id,
  });
  verificationFailures.add(!verified);
}
