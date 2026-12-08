package com.specmatch.core.organization;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;

/** Turns "Acme Retail Pvt. Ltd." into a unique URL-safe slug like "acme-retail-pvt-ltd" (or "...-3f9a" on collision). */
@Component
public class SlugGenerator {

    private static final int MAX_BASE_LENGTH = 60;
    private static final int MAX_ATTEMPTS = 5;

    private final OrganizationRepository organizationRepository;
    private final SecureRandom random = new SecureRandom();

    public SlugGenerator(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public String uniqueSlugFor(String name) {
        String base = slugify(name);
        if (!organizationRepository.existsBySlug(base)) {
            return base;
        }
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = base + "-" + randomSuffix();
            if (!organizationRepository.existsBySlug(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique slug for organization name: " + name);
    }

    static String slugify(String name) {
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+)|(-+$)", "");
        if (slug.length() > MAX_BASE_LENGTH) {
            slug = slug.substring(0, MAX_BASE_LENGTH).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "org" : slug;
    }

    private String randomSuffix() {
        byte[] bytes = new byte[2];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
