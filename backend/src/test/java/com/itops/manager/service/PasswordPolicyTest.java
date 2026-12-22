package com.itops.manager.service;

import com.itops.manager.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Hafta 2: eşdeğer bölgeleme ve sınır değer analizi.
 *
 * Gereksinim: parola en az 8 karakter, en fazla 72 bayt olmalı; yalnızca boşluktan oluşamaz.
 *   Alt sınır (karakter): 7 ret     | 8 kabul  | 9 kabul
 *   Üst sınır (bayt):     71 kabul  | 72 kabul | 73 ret
 */
class PasswordPolicyTest {

    @ParameterizedTest(name = "{0} karakter: kabul")
    @ValueSource(ints = {8, 9, 71, 72})
    void shouldAcceptPasswordInsideLimits(int length) {
        String password = "a".repeat(length);

        assertDoesNotThrow(() -> PasswordPolicy.validate(password));
    }

    @ParameterizedTest(name = "{0} karakter: ret")
    @ValueSource(ints = {0, 7})
    void shouldRejectPasswordShorterThan8Characters(int length) {
        String password = "a".repeat(length);

        ApiException error = assertThrows(ApiException.class, () -> PasswordPolicy.validate(password));

        assertEquals("Parola en az 8 karakter olmalıdır", error.getMessage());
    }

    @Test
    void shouldRejectNullPassword() {
        ApiException error = assertThrows(ApiException.class, () -> PasswordPolicy.validate(null));

        assertEquals("Parola en az 8 karakter olmalıdır", error.getMessage());
    }

    @Test
    void shouldRejectPasswordLongerThan72Bytes() {
        String password = "a".repeat(73);

        ApiException error = assertThrows(ApiException.class, () -> PasswordPolicy.validate(password));

        assertEquals("Parola en fazla 72 bayt olabilir", error.getMessage());
    }

    /** 'ş' UTF-8'de 2 bayttır: 37 karakter = 74 bayt. Sınırın karakter değil bayt olduğunu gösterir. */
    @Test
    void shouldMeasureUpperLimitInBytes() {
        String password = "ş".repeat(37);

        ApiException error = assertThrows(ApiException.class, () -> PasswordPolicy.validate(password));

        assertEquals("Parola en fazla 72 bayt olabilir", error.getMessage());
    }

    @Test
    void shouldRejectPasswordMadeOfSpaces() {
        String password = " ".repeat(8);

        ApiException error = assertThrows(ApiException.class, () -> PasswordPolicy.validate(password));

        assertEquals("Parola yalnızca boşluktan oluşamaz", error.getMessage());
    }
}
