import http from 'k6/http';
import { check, sleep } from 'k6';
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

const registrationFailures = new Rate('delivery_registration_failures');
const completionFailures = new Rate('delivery_completion_failures');
const endToEndDuration = new Trend('delivery_end_to_end_duration', true);

const vus = numberEnv('VUS', 10);
const iterations = numberEnv('ITERATIONS', 100);
const pollInterval = numberEnv('POLL_INTERVAL', 0.2);
const maxWaitSeconds = numberEnv('MAX_WAIT_SECONDS', 30);
const p95Millis = numberEnv('P95_MS', 5000);

export const options = {
  scenarios: {
    delivery_completion: {
      executor: 'shared-iterations',
      vus,
      iterations,
      maxDuration: __ENV.MAX_DURATION || '5m',
    },
  },
  thresholds: {
    delivery_registration_failures: ['rate<0.01'],
    delivery_completion_failures: ['rate<0.01'],
    delivery_end_to_end_duration: [`p(95)<${p95Millis}`],
  },
};

export function setup() {
  return { testRunId: runId('delivery') };
}

export default function (data) {
  const id = requestId(data.testRunId, execution.scenario.iterationInTest);
  const startedAt = Date.now();
  const registration = http.post(
    `${baseUrl}/notifications`,
    notificationPayload(id),
    { ...jsonHeaders, tags: { operation: 'delivery-register' } },
  );

  const accepted = isAccepted(registration, id);
  registrationFailures.add(!accepted);
  if (!accepted) {
    completionFailures.add(true);
    return;
  }

  const deadline = startedAt + maxWaitSeconds * 1000;
  let completed = false;
  let finalStatus = null;

  while (Date.now() < deadline) {
    const result = http.get(`${baseUrl}/notifications/requests/${id}`, {
      tags: { operation: 'delivery-status' },
    });

    if (result.status === 200) {
      finalStatus = result.json('data.status');
      if (finalStatus === 'SENT') {
        completed = true;
        break;
      }
      if (['FAILED', 'DELIVERY_UNKNOWN', 'DEAD'].includes(finalStatus)) {
        break;
      }
    }

    sleep(pollInterval);
  }

  check(finalStatus, {
    'notification reaches SENT': (status) => status === 'SENT',
  });
  completionFailures.add(!completed);
  if (completed) {
    endToEndDuration.add(Date.now() - startedAt);
  }
}
