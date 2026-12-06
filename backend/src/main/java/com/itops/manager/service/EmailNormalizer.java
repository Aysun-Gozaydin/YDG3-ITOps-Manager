package com.itops.manager.service;

import java.util.Locale;

/**
 * E-postayı veritabanındaki biçime getirir (ck_employees_email_lowercase: email = lower(email)).
 * Locale.ROOT bilinçli: Turkce locale'de "I".toLowerCase() = "ı" olur ve eşleşme bozulur.
 */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
