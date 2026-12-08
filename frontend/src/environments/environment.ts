/**
 * Production build. The browser only ever talks to its own origin: a reverse proxy (Nginx, added
 * with Docker later) routes /api/v1/notifications -> insight-service, /api -> core-service and
 * /socket.io -> realtime-gateway. No backend hostnames or secrets are compiled into the bundle.
 */
export const environment = {
  production: true,
  apiBaseUrl: '/api/v1',
  realtimeUrl: '',
  realtimePath: '/socket.io',
};
