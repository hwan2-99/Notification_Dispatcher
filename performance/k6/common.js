import { check } from 'k6';

export const baseUrl = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export const jsonHeaders = {
  headers: {
    'Content-Type': 'application/json',
  },
};

export function numberEnv(name, fallback) {
  const value = Number(__ENV[name]);
  return Number.isFinite(value) && value > 0 ? value : fallback;
}

export function runId(prefix) {
  const configured = __ENV.RUN_ID;
  return configured && configured.trim().length > 0
    ? configured.trim()
    : `${prefix}-${Date.now().toString(36)}`;
}

export function requestId(testRunId, iteration) {
  return `${testRunId}-${iteration}`.slice(0, 100);
}

export function notificationPayload(id) {
  return JSON.stringify({
    requestId: id,
    requesterId: __ENV.REQUESTER_ID || 'k6-requester',
    recipient: `${id}@example.com`,
    channel: 'EMAIL',
    title: 'k6 performance test',
    content: 'notification performance test message',
  });
}

export function isAccepted(response, expectedRequestId) {
  return check(response, {
    'registration returns 202': (result) => result.status === 202,
    'registration response succeeds': (result) => result.json('success') === true,
    'registration response keeps requestId': (result) => result.json('data.requestId') === expectedRequestId,
  });
}
