package com.itops.manager.service;

import com.itops.manager.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Hafta 3: karar tablosu testi. Tablodaki her kural (K1-K5) için bir test vardır.
 *
 * Gereksinim: garanti tarihleri ya birlikte girilir ya da ikisi de boş bırakılır;
 * bitiş tarihi başlangıç tarihinden önce olamaz.
 *
 *   Koşul                     | K1    | K2  | K3  | K4    | K5
 *   Başlangıç girildi mi?     | H     | E   | H   | E     | E
 *   Bitiş girildi mi?         | H     | H   | E   | E     | E
 *   Bitiş başlangıçtan önce?  | -     | -   | -   | H     | E
 *   Sonuç                     | kabul | ret | ret | kabul | ret
 */
class AssetWarrantyTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 10);

    @Test
    void k1_shouldAcceptWhenBothDatesAreEmpty() {
        assertDoesNotThrow(() -> AssetValidation.validateWarranty(null, null));
    }

    @Test
    void k2_shouldRejectWhenOnlyStartDateIsGiven() {
        ApiException error = assertThrows(ApiException.class,
                () -> AssetValidation.validateWarranty(START, null));

        assertEquals("Garanti başlangıç ve bitiş tarihi birlikte girilmeli veya ikisi de boş bırakılmalı",
                error.getMessage());
    }

    @Test
    void k3_shouldRejectWhenOnlyEndDateIsGiven() {
        LocalDate end = LocalDate.of(2028, 1, 10);

        ApiException error = assertThrows(ApiException.class,
                () -> AssetValidation.validateWarranty(null, end));

        assertEquals("Garanti başlangıç ve bitiş tarihi birlikte girilmeli veya ikisi de boş bırakılmalı",
                error.getMessage());
    }

    @Test
    void k4_shouldAcceptWhenEndDateIsAfterStartDate() {
        LocalDate end = LocalDate.of(2028, 1, 10);

        assertDoesNotThrow(() -> AssetValidation.validateWarranty(START, end));
    }

    /** K4'ün sınırı: aynı gün "önce" sayılmaz, bu yüzden kabul edilir. */
    @Test
    void k4_shouldAcceptWhenDatesAreTheSameDay() {
        LocalDate end = LocalDate.of(2026, 1, 10);

        assertDoesNotThrow(() -> AssetValidation.validateWarranty(START, end));
    }

    /** K5'in sınırı: başlangıçtan yalnızca bir gün önce. */
    @Test
    void k5_shouldRejectWhenEndDateIsOneDayBeforeStartDate() {
        LocalDate end = LocalDate.of(2026, 1, 9);

        ApiException error = assertThrows(ApiException.class,
                () -> AssetValidation.validateWarranty(START, end));

        assertEquals("Garanti bitiş tarihi başlangıç tarihinden önce olamaz", error.getMessage());
    }
}
