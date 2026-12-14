import http from 'node:http';

const maxBodyLength = 1_000_000;
const port = positiveNumber(process.env.MOCK_PORT, 8081);
const delayMillis = nonNegativeNumber(process.env.MOCK_DELAY_MS, 0);
const failFirst = nonNegativeNumber(process.env.MOCK_FAIL_FIRST, 0);
const failureStatus = statusCode(process.env.MOCK_FAILURE_STATUS, 500);
const retryAfter = process.env.MOCK_RETRY_AFTER || '1';
const attempts = new Map();

const server = http.createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/health') {
    sendJson(response, 200, {
      status: 'UP',
      delayMillis,
      failFirst,
      failureStatus,
      retryAfter,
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

    const currentAttempt = (attempts.get(requestId) || 0) + 1;
    attempts.set(requestId, currentAttempt);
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

    attempts.delete(requestId);
    sendJson(response, 200, {
      result: 'SUCCESS',
      requestId,
      channelType: payload.channelType,
      processedAt: new Date().toISOString(),
      latencyMs: delayMillis,
    });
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
