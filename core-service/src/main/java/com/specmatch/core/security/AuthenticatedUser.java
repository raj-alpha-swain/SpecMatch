package com.specmatch.core.security;

import com.specmatch.core.user.UserRole;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The caller, as proven by a verified access token. Every query that touches tenant data
 * must filter by {@link #organizationId()} taken from here, never from the request body or URL.
 */
public record AuthenticatedUser(Long userId, Long organizationId, UserRole role) {

    public static AuthenticatedUser from(Jwt jwt) {
        Object organization = jwt.getClaim(TokenClaims.ORGANIZATION_ID);
        String role = jwt.getClaimAsString(TokenClaims.ROLE);
        if (!(organization instanceof Number) || role == null || jwt.getSubject() == null) {
            throw new BadCredentialsException("Access token is missing required claims");
        }
        try {
            return new AuthenticatedUser(
                    Long.valueOf(jwt.getSubject()),
                    ((Number) organization).longValue(),
                    UserRole.valueOf(role));
        } catch (IllegalArgumentException e) {
            throw new BadCredentialsException("Access token has malformed claims");
        }
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
