package com.specmatch.core.auth;

import java.time.Instant;

/** The raw token value exists only here, on its way into an HttpOnly cookie. It is never logged or stored. */
public record IssuedRefreshToken(String value, Instant expiresAt) {

    @Override
    public String toString() {
        return "IssuedRefreshToken[value=***, expiresAt=" + expiresAt + "]";
    }
}
