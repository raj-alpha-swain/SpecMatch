package com.specmatch.core.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * JWT settings bound from {@code app.security.jwt.*}.
 *
 * @param issuer             value of the {@code iss} claim; every service checks it
 * @param audience           value of the {@code aud} claim for user access tokens
 * @param accessTokenTtl     lifetime of access tokens (short: they cannot be revoked)
 * @param refreshTokenTtl    lifetime of refresh tokens (long: they are revocable, stored hashed)
 * @param privateKeyPath     PKCS#8 PEM file with the RSA private key (signing)
 * @param publicKeyPath      X.509 PEM file with the RSA public key (verification, JWKS)
 * @param keyId              {@code kid} header value, lets verifiers pick the right key during rotation
 * @param allowEphemeralKeys if true and no key files are configured, generate an in-memory key pair (dev only)
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        @NotBlank String issuer,
        @NotBlank String audience,
        @NotNull Duration accessTokenTtl,
        @NotNull Duration refreshTokenTtl,
        String privateKeyPath,
        String publicKeyPath,
        @NotBlank String keyId,
        boolean allowEphemeralKeys) {
}
