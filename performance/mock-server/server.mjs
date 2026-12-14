import http from 'node:http';

const maxBodyLength = 1_000_000;
const port = positiveNumber(process.env.MOCK_PORT, 8081);
const delayMillis = nonNegativeNumber(process.env.MOCK_DELAY_MS, 0);
const failFirst = nonNegativeNumber(process.env.MOCK_FAIL_FIRST, 0);
const failureStatus = statusCode(process.env.MOCK_FAILURE_STATUS, 500);
const retryAfter = process.env.MOCK_RETRY_AFTER || '1';
const attempts = new Map();
const completedDeliveries = new Map();
let providerCallCount = 0;
let idempotencyReplayCount = 0;

const server = http.createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/health') {
    sendJson(response, 200, {
      status: 'UP',
      delayMillis,
      failFirst,
      failureStatus,
      retryAfter,
      providerCallCount,
      uniqueDeliveryCount: completedDeliveries.size,
      idempotencyReplayCount,
    });
    return;
  }

  if (request.method === 'GET' && request.url === '/metrics') {
    sendJson(response, 200, {
      providerCallCount,
      uniqueDeliveryCount: completedDeliveries.size,
      idempotencyReplayCount,
    });
    return;
  }

  if (request.method !== 'POST' || request.url !== '/mock/send') {
    sendJson(response, 404, { message: 'Not Found' });
    return;
  }

  try {
    const payload = JSON.parse(await readBody(request));
    const requestId = payload.requestId;
    if (typeof requestId !== 'string' || requestId.length === 0) {
      sendJson(response, 400, { message: 'requestId is required' });
      return;
    }
    const idempotencyKey = request.headers['idempotency-key'];
    if (idempotencyKey !== requestId) {
      sendJson(response, 400, { message: 'Idempotency-Key must match requestId' });
      return;
    }

    providerCallCount += 1;
    const fingerprint = JSON.stringify(payload);
    const completedDelivery = completedDeliveries.get(idempotencyKey);
    if (completedDelivery) {
      if (completedDelivery.fingerprint !== fingerprint) {
        sendJson(response, 409, { message: 'Idempotency-Key payload conflict', requestId });
        return;
      }
      idempotencyReplayCount += 1;
      response.setHeader('Idempotency-Replayed', 'true');
      sendJson(response, 200, completedDelivery.response);
      return;
    }

    const currentAttempt = (attempts.get(idempotencyKey) || 0) + 1;
    attempts.set(idempotencyKey, currentAttempt);
    await delay(delayMillis);

    if (currentAttempt <= failFirst) {
      if (failureStatus === 429) {
        response.setHeader('Retry-After', retryAfter);
      }
      sendJson(response, failureStatus, {
        message: `configured failure ${currentAttempt}/${failFirst}`,
        requestId,
      });
      return;
    }

    attempts.delete(idempotencyKey);
    const successResponse = {
      result: 'SUCCESS',
      requestId,
      channelType: payload.channelType,
      processedAt: new Date().toISOString(),
      latencyMs: delayMillis,
    };
    completedDeliveries.set(idempotencyKey, { fingerprint, response: successResponse });
    sendJson(response, 200, successResponse);
  } catch (error) {
    sendJson(response, 400, { message: error.message });
  }
});

server.listen(port, '0.0.0.0', () => {
  console.log(
    `Mock notification server listening on :${port} `
      + `(delayMs=${delayMillis}, failFirst=${failFirst}, failureStatus=${failureStatus})`,
  );
});

function readBody(request) {
  return new Promise((resolve, reject) => {
    let body = '';
    request.setEncoding('utf8');
    request.on('data', (chunk) => {
      body += chunk;
      if (body.length > maxBodyLength) {
        reject(new Error('request body is too large'));
        request.destroy();
      }
    });
    request.on('end', () => resolve(body));
    request.on('error', reject);
  });
}

function sendJson(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json' });
  response.end(JSON.stringify(body));
}

function delay(milliseconds) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds));
}

function positiveNumber(value, fallback) {
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function nonNegativeNumber(value, fallback) {
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : fallback;
}

function statusCode(value, fallback) {
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed >= 400 && parsed <= 599 ? parsed : fallback;
}
