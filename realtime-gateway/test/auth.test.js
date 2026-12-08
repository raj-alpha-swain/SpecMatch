import assert from 'node:assert/strict';
import { before, test } from 'node:test';
import { SignJWT, createLocalJWKSet, exportJWK, generateKeyPair } from 'jose';
import { createAccessTokenVerifier } from '../src/auth.js';

const ISSUER = 'specmatch-core';
const AUDIENCE = 'specmatch-api';

let privateKey;
let verify;

before(async () => {
  const pair = await generateKeyPair('RS256');
  privateKey = pair.privateKey;
  const jwk = { ...(await exportJWK(pair.publicKey)), kid: 'test-key', alg: 'RS256', use: 'sig' };
  verify = createAccessTokenVerifier({
    keySource: createLocalJWKSet({ keys: [jwk] }),
    issuer: ISSUER,
    audience: AUDIENCE,
  });
});

function token(claims, { audience = AUDIENCE, expiresIn = '15m', key = privateKey } = {}) {
  return new SignJWT(claims)
    .setProtectedHeader({ alg: 'RS256', kid: 'test-key' })
    .setIssuer(ISSUER)
    .setAudience(audience)
    .setSubject('42')
    .setIssuedAt()
    .setExpirationTime(expiresIn)
    .sign(key);
}

test('valid access token yields the user identity', async () => {
  const user = await verify(await token({ org: 7, role: 'ANALYST', name: 'Raj', typ: 'access' }));

  assert.equal(user.userId, '42');
  assert.equal(user.organizationId, '7');
  assert.equal(user.role, 'ANALYST');
  assert.ok(user.expiresAt > Date.now());
});

test('token for another audience is rejected', async () => {
  const jwt = await token({ org: 7, role: 'ANALYST', typ: 'access' }, { audience: 'other-api' });
  await assert.rejects(verify(jwt));
});

test('expired token is rejected', async () => {
  const jwt = await token({ org: 7, role: 'ANALYST', typ: 'access' }, { expiresIn: '-1m' });
  await assert.rejects(verify(jwt));
});

test('token signed with an unknown key is rejected', async () => {
  const attacker = await generateKeyPair('RS256');
  const jwt = await token({ org: 7, role: 'ADMIN', typ: 'access' }, { key: attacker.privateKey });
  await assert.rejects(verify(jwt));
});

test('non-access tokens are rejected', async () => {
  const jwt = await token({ org: 7, role: 'ANALYST', typ: 'service' });
  await assert.rejects(verify(jwt), /not an access token/);
});
