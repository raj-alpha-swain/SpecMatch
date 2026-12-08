package com.specmatch.core.security;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

/**
 * Publishes the PUBLIC signing key as a JSON Web Key Set. insight-service, realtime-gateway and
 * ml-service fetch this once, cache it, and verify every token locally. Re-fetch happens only when
 * a token carries an unknown {@code kid} (key rotation).
 */
@RestController
@Tag(name = "Keys", description = "Public keys for verifying SpecMatch access tokens")
public class JwkSetController {

    private final JwtKeyProvider keyProvider;

    public JwkSetController(JwtKeyProvider keyProvider) {
        this.keyProvider = keyProvider;
    }

    @GetMapping("/.well-known/jwks.json")
    @Operation(summary = "JSON Web Key Set used to verify access tokens")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(keyProvider.publicJwkSet().toJSONObject());
    }
}
