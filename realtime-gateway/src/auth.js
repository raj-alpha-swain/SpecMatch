import { createRemoteJWKSet, jwtVerify } from 'jose';

/**
 * Public keys from core-service's JWKS endpoint. jose caches them and only re-downloads when a
 * token arrives with an unknown `kid` (key rotation), at most once per cooldown window.
 */
export function remoteKeySource(jwksUri) {
  return createRemoteJWKSet(new URL(jwksUri), {
    cacheMaxAge: 10 * 60 * 1000,
    cooldownDuration: 30 * 1000,
    timeoutDuration: 5 * 1000,
  });
}

/**
 * Same checks as the Spring services: RS256 signature, exp/nbf, iss, aud, plus typ=access.
 * `keySource` is injectable so tests can use a local key set.
 */
export function createAccessTokenVerifier({ keySource, issuer, audience }) {
  return async function verifyAccessToken(token) {
    const { payload } = await jwtVerify(token, keySource, {
      issuer,
      audience,
      algorithms: ['RS256'],
    });
    if (payload.typ !== 'access') {
      throw new Error('Token is not an access token');
    }
    if (typeof payload.sub !== 'string' || payload.org === undefined || typeof payload.role !== 'string') {
      throw new Error('Token is missing required claims');
    }
    return {
      userId: payload.sub,
      organizationId: String(payload.org),
      role: payload.role,
      name: typeof payload.name === 'string' ? payload.name : '',
      expiresAt: payload.exp * 1000,
    };
  };
}
