package com.specmatch.core.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.UUID;

/**
 * Owns the RSA key pair used to sign JWTs.
 * <p>
 * core-service is the only holder of the private key. Every other service (insight-service,
 * realtime-gateway, ml-service) verifies tokens with the public key it downloads from
 * {@code /.well-known/jwks.json}, so no shared secret ever leaves this process.
 */
@Component
public class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);

    private final RSAPublicKey publicKey;
    private final RSAKey signingJwk;
    private final String keyId;

    public JwtKeyProvider(JwtProperties properties) {
        boolean hasKeyFiles = hasText(properties.privateKeyPath()) && hasText(properties.publicKeyPath());
        RSAPrivateKey privateKey;
        if (hasKeyFiles) {
            privateKey = PemKeys.readPrivateKey(properties.privateKeyPath());
            this.publicKey = PemKeys.readPublicKey(properties.publicKeyPath());
            this.keyId = properties.keyId();
            log.info("Loaded JWT signing key '{}' from {}", keyId, properties.privateKeyPath());
        } else if (properties.allowEphemeralKeys()) {
            KeyPair pair = generateRsaKeyPair();
            privateKey = (RSAPrivateKey) pair.getPrivate();
            this.publicKey = (RSAPublicKey) pair.getPublic();
            this.keyId = "ephemeral-" + UUID.randomUUID();
            log.warn("No JWT key files configured: using an in-memory RSA key pair '{}'. "
                    + "All tokens become invalid when this process restarts. Never run production like this.", keyId);
        } else {
            throw new IllegalStateException("JWT key files are required: set JWT_PRIVATE_KEY_PATH and JWT_PUBLIC_KEY_PATH "
                    + "(or JWT_ALLOW_EPHEMERAL_KEYS=true for local development).");
        }
        this.signingJwk = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(keyId)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
    }

    /** Full key (private + public). Only the JwtEncoder may use this. */
    public RSAKey signingJwk() {
        return signingJwk;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    public String keyId() {
        return keyId;
    }

    /** Public part only, safe to publish at the JWKS endpoint. */
    public JWKSet publicJwkSet() {
        return new JWKSet(signingJwk.toPublicJWK());
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA is not available in this JVM", e);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
