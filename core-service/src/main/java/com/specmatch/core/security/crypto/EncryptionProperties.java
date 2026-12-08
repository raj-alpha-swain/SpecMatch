package com.specmatch.core.security.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param key Base64-encoded 256-bit AES key, supplied only through the environment. */
@ConfigurationProperties(prefix = "app.security.encryption")
public record EncryptionProperties(String key) {
}
