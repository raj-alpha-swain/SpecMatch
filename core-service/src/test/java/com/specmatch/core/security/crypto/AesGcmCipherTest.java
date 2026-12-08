package com.specmatch.core.security.crypto;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmCipherTest {

    private final AesGcmCipher cipher = new AesGcmCipher(new EncryptionProperties(randomKey()));

    @Test
    void encryptThenDecryptReturnsOriginalText() {
        byte[] encrypted = cipher.encrypt("+91 98765 43210");

        assertThat(cipher.decrypt(encrypted)).isEqualTo("+91 98765 43210");
    }

    @Test
    void sameInputEncryptsDifferentlyEachTime() {
        byte[] first = cipher.encrypt("same value");
        byte[] second = cipher.encrypt("same value");

        assertThat(first).isNotEqualTo(second); // random IV per value
    }

    @Test
    void tamperedCiphertextIsRejected() {
        byte[] encrypted = cipher.encrypt("secret");
        encrypted[encrypted.length - 1] ^= 0x01;

        assertThatThrownBy(() -> cipher.decrypt(encrypted)).isInstanceOf(EncryptionException.class);
    }

    @Test
    void valueEncryptedWithAnotherKeyIsRejected() {
        AesGcmCipher otherCipher = new AesGcmCipher(new EncryptionProperties(randomKey()));
        byte[] encrypted = otherCipher.encrypt("secret");

        assertThatThrownBy(() -> cipher.decrypt(encrypted)).isInstanceOf(EncryptionException.class);
    }

    @Test
    void keyMustBe256Bits() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new AesGcmCipher(new EncryptionProperties(shortKey)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    private static String randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
