import { createServer } from 'node:http';
import express from 'express';
import { Server } from 'socket.io';
import { PresenceRegistry } from './presence.js';
import { rooms } from './rooms.js';

const MAX_TIMER_MS = 2_147_483_647;

/**
 * Builds the gateway without starting it (index.js listens; tests listen on a random port).
 *
 * Connection lifecycle:
 *  1. Browser connects with `auth: { token: <access JWT> }`.
 *  2. Middleware verifies the JWT (signature via core's JWKS, iss, aud, exp). Failure -> connect_error.
 *  3. Socket joins org:<org> and user:<id>; presence is broadcast to the organization room.
 *  4. On token expiry the socket is disconnected and the client reconnects with a refreshed token.
 *
 * Day 5 adds POST /internal/v1/events (service-token protected) so insight-service can push
 * bulk-job progress, notifications and catalogue alerts into these rooms.
 */
export function createGateway({ corsOrigins, verifyAccessToken, logger = console }) {
  const app = express();
  app.disable('x-powered-by');

  const httpServer = createServer(app);
  const io = new Server(httpServer, {
    cors: { origin: corsOrigins, credentials: true },
    serveClient: false,
  });
  const presence = new PresenceRegistry();

  app.get('/health', (_req, res) => {
    res.json({ status: 'UP', connections: io.engine.clientsCount });
  });

  io.use(async (socket, next) => {
    const token = socket.handshake.auth?.token;
    if (typeof token !== 'string' || token.length === 0) {
      return next(unauthorized('AUTH_REQUIRED'));
    }
    try {
      socket.data.user = await verifyAccessToken(token);
      return next();
    } catch (error) {
      logger.warn?.(`Rejected socket ${socket.id}: ${error.message}`);
      return next(unauthorized('INVALID_TOKEN'));
    }
  });

  io.on('connection', (socket) => {
    const user = socket.data.user;
    const organizationRoom = rooms.organization(user.organizationId);

    socket.join(organizationRoom);
    socket.join(rooms.user(user.userId));
    if (presence.connect(user.organizationId, user, socket.id)) {
      broadcastPresence(user.organizationId);
    }

    socket.emit('session:ready', {
      userId: user.userId,
      organizationId: user.organizationId,
      onlineUsers: presence.onlineUsers(user.organizationId),
    });

    const msUntilExpiry = Math.min(Math.max(user.expiresAt - Date.now(), 0), MAX_TIMER_MS);
    const expiryTimer = setTimeout(() => {
      socket.emit('session:expired');
      socket.disconnect(true);
    }, msUntilExpiry);

    socket.on('disconnect', () => {
      clearTimeout(expiryTimer);
      if (presence.disconnect(user.organizationId, user.userId, socket.id)) {
        broadcastPresence(user.organizationId);
      }
    });
  });

  function broadcastPresence(organizationId) {
    io.to(rooms.organization(organizationId)).emit('presence:update', {
      onlineUsers: presence.onlineUsers(organizationId),
    });
  }

  return { app, httpServer, io, presence };
}

function unauthorized(code) {
  const error = new Error('Unauthorized');
  error.data = { code };
  return error;
}
