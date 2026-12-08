package com.specmatch.core.security;

import java.time.Instant;

public record IssuedAccessToken(String value, Instant expiresAt, long expiresInSeconds) {
}
