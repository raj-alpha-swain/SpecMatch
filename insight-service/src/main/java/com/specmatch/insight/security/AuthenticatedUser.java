package com.specmatch.insight.security;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;

/** The caller as proven by a verified core-issued access token. */
public record AuthenticatedUser(Long userId, Long organizationId, String role) {

    public static AuthenticatedUser from(Jwt jwt) {
        Object organization = jwt.getClaim(TokenClaims.ORGANIZATION_ID);
        String role = jwt.getClaimAsString(TokenClaims.ROLE);
        if (!(organization instanceof Number) || role == null || jwt.getSubject() == null) {
            throw new BadCredentialsException("Access token is missing required claims");
        }
        try {
            return new AuthenticatedUser(Long.valueOf(jwt.getSubject()), ((Number) organization).longValue(), role);
        } catch (NumberFormatException e) {
            throw new BadCredentialsException("Access token has a malformed subject");
        }
    }
}
