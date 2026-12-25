package com.itops.manager.service;

import com.itops.manager.exception.ApiException;

import java.nio.charset.StandardCharsets;

/**
 * Basit parola kuralı: en az 8 karakter, en fazla 72 BAYT.
 * 72 bayt bcrypt'in üst sınırdır (Spring Security bunu aşan parolayı reddeder); Turkce karakterler
 * UTF-8'de 2 bayt olduğu için karakter değil bayt sayılır.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() <= MIN_LENGTH) {
            throw ApiException.badRequest("Parola en az " + MIN_LENGTH + " karakter olmalıdır");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw ApiException.badRequest("Parola en fazla " + MAX_BYTES + " bayt olabilir");
        }
        if (password.isBlank()) {
            throw ApiException.badRequest("Parola yalnızca boşluktan oluşamaz");
        }
    }
}
