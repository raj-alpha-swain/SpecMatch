/**
 * All configuration comes from environment variables (no hardcoded URLs in code paths).
 * Defaults match local development.
 */
function csv(value, fallback) {
  return (value ?? fallback)
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
}

export function loadConfig(env = process.env) {
  return Object.freeze({
    port: Number(env.PORT ?? 3000),
    jwksUri: env.CORE_JWKS_URI ?? 'http://localhost:8080/.well-known/jwks.json',
    jwtIssuer: env.JWT_ISSUER ?? 'specmatch-core',
    jwtAudience: env.JWT_AUDIENCE ?? 'specmatch-api',
    corsOrigins: csv(env.CORS_ALLOWED_ORIGINS, 'http://localhost:4200'),
  });
}
