package com.specmatch.core.security.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * JPA converter: entity field holds plaintext, the database column holds AES-GCM ciphertext.
 * Use with {@code @Convert(converter = EncryptedStringConverter.class)} on a VARBINARY column.
 * <p>
 * Spring Boot plugs Spring's bean container into Hibernate, so this converter gets the
 * {@link AesGcmCipher} bean through constructor injection.
 * <p>
 * Trade-off: encrypted columns cannot be searched with LIKE or indexed for lookups. Only encrypt
 * fields you display, never fields you filter on.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, byte[]> {

    private final AesGcmCipher cipher;

    public EncryptedStringConverter(AesGcmCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public byte[] convertToDatabaseColumn(String attribute) {
        if (attribute == null) {
            return null;
        }
        return cipher.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(byte[] dbData) {
        if (dbData == null) {
            return null;
        }
        return cipher.decrypt(dbData);
    }
}
