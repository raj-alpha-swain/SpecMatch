import assert from 'node:assert/strict';
import { once } from 'node:events';
import { after, before, test } from 'node:test';
import { io as connect } from 'socket.io-client';
import { createGateway } from '../src/server.js';

// Fake verifier: maps opaque test tokens to identities, so these tests focus on rooms and presence.
const USERS = {
  'analyst-a': { userId: '1', organizationId: '7', role: 'ANALYST', name: 'Asha' },
  'admin-b': { userId: '2', organizationId: '7', role: 'ADMIN', name: 'Bilal' },
  'analyst-other-org': { userId: '9', organizationId: '8', role: 'ANALYST', name: 'Dev' },
};

async function verifyAccessToken(token) {
  const user = USERS[token];
  if (!user) throw new Error('bad token');
  return { ...user, expiresAt: Date.now() + 60_000 };
}

let gateway;
let url;
const sockets = [];

before(async () => {
  gateway = createGateway({ corsOrigins: ['http://localhost:4200'], verifyAccessToken, logger: {} });
  gateway.httpServer.listen(0);
  await once(gateway.httpServer, 'listening');
  url = `http://localhost:${gateway.httpServer.address().port}`;
});

after(() => {
  for (const socket of sockets) socket.disconnect();
  gateway.io.close();
});

function client(token) {
  const socket = connect(url, { auth: { token }, transports: ['websocket'], reconnection: false, forceNew: true });
  sockets.push(socket);
  return socket;
}

test('connection without a valid token is refused with a machine-readable code', async () => {
  const socket = client('forged');
  const [error] = await once(socket, 'connect_error');
  assert.equal(error.data.code, 'INVALID_TOKEN');
});

test('members see each other come and go; other organizations never leak into presence', async () => {
  const asha = client('analyst-a');
  const [readyA] = await once(asha, 'session:ready');
  assert.deepEqual(readyA.onlineUsers, [{ userId: '1', name: 'Asha' }]);

  const presenceSeenByAsha = once(asha, 'presence:update');
  const bilal = client('admin-b');
  await once(bilal, 'session:ready');
  const [update] = await presenceSeenByAsha;
  assert.deepEqual(update.onlineUsers.map((u) => u.name).sort(), ['Asha', 'Bilal']);

  const dev = client('analyst-other-org');
  const [readyD] = await once(dev, 'session:ready');
  assert.deepEqual(readyD.onlineUsers, [{ userId: '9', name: 'Dev' }], 'other organization sees only its own members');

  const offline = once(asha, 'presence:update');
  bilal.disconnect();
  const [afterLeave] = await offline;
  assert.deepEqual(afterLeave.onlineUsers, [{ userId: '1', name: 'Asha' }]);
});

test('health endpoint reports UP', async () => {
  const response = await fetch(`${url}/health`);
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.status, 'UP');
});
