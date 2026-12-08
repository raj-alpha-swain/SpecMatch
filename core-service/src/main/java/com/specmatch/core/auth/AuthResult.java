package com.specmatch.core.auth;

import com.specmatch.core.auth.dto.AuthResponse;

/** What the service hands the controller: a JSON body plus a refresh token that becomes a cookie. */
public record AuthResult(AuthResponse body, IssuedRefreshToken refreshToken) {
}
