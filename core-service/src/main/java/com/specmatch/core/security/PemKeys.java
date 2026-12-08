package com.specmatch.core.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Reads RSA keys from PEM files produced by OpenSSL:
 * <pre>
 *   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem   (BEGIN PRIVATE KEY)
 *   openssl pkey -in private.pem -pubout -out public.pem                             (BEGIN PUBLIC KEY)
 * </pre>
 */
final class PemKeys {

    private PemKeys() {
    }

    static RSAPrivateKey readPrivateKey(String path) {
        byte[] der = decode(read(path), "PRIVATE KEY", path);
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            return (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid RSA private key in " + path + " (expected PKCS#8 PEM)", e);
        }
    }

    static RSAPublicKey readPublicKey(String path) {
        byte[] der = decode(read(path), "PUBLIC KEY", path);
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid RSA public key in " + path + " (expected X.509 PEM)", e);
        }
    }

    private static String read(String path) {
        try {
            return Files.readString(Path.of(path), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read key file " + Path.of(path).toAbsolutePath(), e);
        }
    }

    private static byte[] decode(String pem, String type, String path) {
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";
        int start = pem.indexOf(begin);
        int stop = pem.indexOf(end);
        if (start < 0 || stop < 0) {
            throw new IllegalStateException("Expected a '" + begin + "' block in " + path);
        }
        String base64 = pem.substring(start + begin.length(), stop).replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }
}
