import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import net from 'node:net';
import { after, before, test } from 'node:test';

let child;
let baseUrl;

before(async () => {
  const port = await availablePort();
  baseUrl = `http://127.0.0.1:${port}`;
  child = spawn(process.execPath, [new URL('./server.mjs', import.meta.url).pathname], {
    env: { ...process.env, MOCK_PORT: String(port) },
    stdio: ['ignore', 'pipe', 'pipe'],
  });
  await waitUntilHealthy();
});

after(async () => {
  if (child && child.exitCode === null) {
    child.kill('SIGTERM');
    await once(child, 'exit');
  }
});

test('같은 Idempotency-Key 재호출은 실제 발송 결과를 재사용한다', async () => {
  const payload = {
    requestId: 'failure-after-provider-success',
    channelType: 'EMAIL',
    receiver: 'user@example.com',
    message: '장애 복구 테스트',
    metadata: {},
  };

  const first = await send(payload);
  const replay = await send(payload);
  const metrics = await fetch(`${baseUrl}/metrics`).then((response) => response.json());

  assert.equal(first.response.status, 200);
  assert.equal(replay.response.status, 200);
  assert.deepEqual(replay.body, first.body);
  assert.equal(replay.response.headers.get('Idempotency-Replayed'), 'true');
  assert.deepEqual(metrics, {
    providerCallCount: 2,
    uniqueDeliveryCount: 1,
    idempotencyReplayCount: 1,
  });
});

async function send(payload) {
  const response = await fetch(`${baseUrl}/mock/send`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Idempotency-Key': payload.requestId,
    },
    body: JSON.stringify(payload),
  });
  return { response, body: await response.json() };
}

async function waitUntilHealthy() {
  const deadline = Date.now() + 5_000;
  while (Date.now() < deadline) {
    try {
      const response = await fetch(`${baseUrl}/health`);
      if (response.ok) {
        return;
      }
    } catch {
      // 서버가 listen을 시작할 때까지 재시도한다.
    }
    await new Promise((resolve) => setTimeout(resolve, 25));
  }
  throw new Error('Mock notification server did not become healthy');
}

function availablePort() {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const address = server.address();
      server.close(() => resolve(address.port));
    });
  });
}
