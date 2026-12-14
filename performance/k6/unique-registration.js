import http from 'k6/http';
import execution from 'k6/execution';
import { Rate, Trend } from 'k6/metrics';
import {
  baseUrl,
  isAccepted,
  jsonHeaders,
  notificationPayload,
  numberEnv,
  requestId,
  runId,
} from './common.js';

const registrationFailures = new Rate('registration_failures');
const registrationDuration = new Trend('registration_duration', true);

const rate = numberEnv('RATE', 20);
const preAllocatedVUs = numberEnv('PRE_ALLOCATED_VUS', 20);
const maxVUs = numberEnv('MAX_VUS', 100);
const p95Millis = numberEnv('P95_MS', 500);
const totalRequests = numberEnv('TOTAL_REQUESTS', Number.MAX_SAFE_INTEGER);

export const options = {
  scenarios: {
    unique_registration: {
      executor: 'constant-arrival-rate',
      rate,
      timeUnit: '1s',
      duration: __ENV.DURATION || '30s',
      preAllocatedVUs,
      maxVUs,
    },
  },
  thresholds: {
    registration_failures: ['rate<0.01'],
    registration_duration: [`p(95)<${p95Millis}`],
    dropped_iterations: ['count==0'],
  },
};

export function setup() {
  return { testRunId: runId('unique') };
}

export default function (data) {
  if (execution.scenario.iterationInTest >= totalRequests) {
    return;
  }
  const id = requestId(data.testRunId, execution.scenario.iterationInTest);
  const response = http.post(
    `${baseUrl}/notifications`,
    notificationPayload(id),
    { ...jsonHeaders, tags: { operation: 'register-unique' } },
  );

  const accepted = isAccepted(response, id);
  registrationFailures.add(!accepted);
  registrationDuration.add(response.timings.duration);
}
