package com.specmatch.insight.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * insight-service only VERIFIES tokens. It has no private key and cannot mint user tokens.
 *
 * @param jwkSetUri core-service's JWKS endpoint, the source of the public keys
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        @NotBlank String issuer,
        @NotBlank String audience,
        @NotBlank String jwkSetUri) {
}
