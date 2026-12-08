package com.specmatch.core.security.crypto;

import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM authenticated encryption for sensitive column values (member phone numbers now;
 * confidential tender references from Day 2).
 * <p>
 * Stored format: {@code [1 byte format version][12 byte random IV][ciphertext + 16 byte auth tag]}.
 * <ul>
 *   <li>A fresh random IV per value: reusing an IV with the same key breaks GCM completely.</li>
 *   <li>The auth tag makes tampering detectable: decrypting modified bytes throws instead of returning garbage.</li>
 *   <li>The version byte leaves room for key rotation (version 2 = new key) without a big-bang re-encryption.</li>
 * </ul>
 * Passwords are NEVER encrypted with this class; they are hashed with BCrypt (one-way).
 */
@Component
public class AesGcmCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final byte FORMAT_VERSION = 1;
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int KEY_LENGTH_BYTES = 32;

    private final SecretKeySpec key;
    private final SecureRandom secureRandom = new SecureRandom();

    public AesGcmCipher(EncryptionProperties properties) {
        if (properties.key() == null || properties.key().isBlank()) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY is not set. Generate one with: openssl rand -base64 32");
        }
        byte[] rawKey;
        try {
            rawKey = Base64.getDecoder().decode(properties.key().trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY is not valid Base64", e);
        }
        if (rawKey.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY must decode to exactly 32 bytes (AES-256), got " + rawKey.length);
        }
        this.key = new SecretKeySpec(rawKey, "AES");
    }

    public byte[] encrypt(String plaintext) {
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(1 + IV_LENGTH_BYTES + ciphertext.length);
            buffer.put(FORMAT_VERSION);
            buffer.put(iv);
            buffer.put(ciphertext);
            return buffer.array();
        } catch (GeneralSecurityException e) {
            throw new EncryptionException("Encryption failed", e);
        }
    }

    public String decrypt(byte[] payload) {
        int minimumLength = 1 + IV_LENGTH_BYTES + TAG_LENGTH_BITS / 8;
        if (payload == null || payload.length < minimumLength) {
            throw new EncryptionException("Encrypted value is too short to be valid");
        }
        if (payload[0] != FORMAT_VERSION) {
            throw new EncryptionException("Unsupported encrypted value format version: " + payload[0]);
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, payload, 1, IV_LENGTH_BYTES));
            int offset = 1 + IV_LENGTH_BYTES;
            byte[] plaintext = cipher.doFinal(payload, offset, payload.length - offset);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new EncryptionException("Decryption failed: wrong key or tampered data", e);
        }
    }
}
