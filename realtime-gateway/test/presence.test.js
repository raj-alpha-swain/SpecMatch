import assert from 'node:assert/strict';
import { test } from 'node:test';
import { PresenceRegistry } from '../src/presence.js';

const RAJ = { userId: '42', name: 'Raj' };

test('user is online while at least one socket is connected', () => {
  const presence = new PresenceRegistry();

  assert.equal(presence.connect('7', RAJ, 'tab-1'), true, 'first socket brings user online');
  assert.equal(presence.connect('7', RAJ, 'tab-2'), false, 'second tab is not a new arrival');
  assert.deepEqual(presence.onlineUsers('7'), [{ userId: '42', name: 'Raj' }]);

  assert.equal(presence.disconnect('7', '42', 'tab-1'), false, 'one tab still open');
  assert.equal(presence.disconnect('7', '42', 'tab-2'), true, 'last tab closed');
  assert.deepEqual(presence.onlineUsers('7'), []);
});

test('organizations are isolated', () => {
  const presence = new PresenceRegistry();
  presence.connect('7', RAJ, 's1');
  presence.connect('8', { userId: '99', name: 'Dev' }, 's2');

  assert.deepEqual(presence.onlineUsers('7'), [{ userId: '42', name: 'Raj' }]);
  assert.deepEqual(presence.onlineUsers('8'), [{ userId: '99', name: 'Dev' }]);
});

test('unknown disconnects are ignored', () => {
  const presence = new PresenceRegistry();
  assert.equal(presence.disconnect('7', '42', 'never-connected'), false);
});
