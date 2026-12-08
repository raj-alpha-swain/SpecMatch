package com.specmatch.core.auth.dto;

import com.specmatch.core.user.dto.UserResponse;

/** Body of login/register/refresh. The refresh token is NOT here: it is set as an HttpOnly cookie. */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserResponse user) {
}
