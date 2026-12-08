package com.specmatch.core.user;

import java.util.Locale;

/** One canonical form for emails so "Raj@Example.com " and "raj@example.com" are the same account. */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
