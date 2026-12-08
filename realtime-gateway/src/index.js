import { createAccessTokenVerifier, remoteKeySource } from './auth.js';
import { loadConfig } from './config.js';
import { createGateway } from './server.js';

const config = loadConfig();

const verifyAccessToken = createAccessTokenVerifier({
  keySource: remoteKeySource(config.jwksUri),
  issuer: config.jwtIssuer,
  audience: config.jwtAudience,
});

const { httpServer, io } = createGateway({ corsOrigins: config.corsOrigins, verifyAccessToken });

httpServer.listen(config.port, () => {
  console.log(`realtime-gateway listening on :${config.port} (JWKS: ${config.jwksUri})`);
});

function shutdown(signal) {
  console.log(`${signal} received, closing sockets`);
  io.close(() => process.exit(0));
  setTimeout(() => process.exit(1), 5000).unref();
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));
