package com.itops.manager.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hafta 8: E2E testi (Selenium). Gerçek tarayıcı, gerçek arayüz, gerçek API ve veritabanı.
 * Uygulama ve tarayıcı docker compose ile açık olmalıdır. Çalıştırma:
 *   mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify
 * Canlı izleme: http://localhost:17900/?autoconnect=1&resize=scale  (yavaş mod için E2E_SLOW_MS=800)
 *
 * Gereksinim: aktif kullanıcı doğru parolayla giriş yapınca ana sayfaya ulaşır;
 * yanlış parolada hata mesajı görür ve giriş sayfasında kalır.
 *
 *   Kural | Verilen                                  | Ne zaman                                  | O hâlde
 *   K1    | Emre Yalçın aktif hesap, giriş sayfası   | doğru e-posta ve parola, "Giriş yap"      | adres "/" olur, başlık "Merhaba, Emre"
 *   K2    | aynı hesap, giriş sayfası                | doğru e-posta, yanlış parola, "Giriş yap" | hata kutusu "E-posta veya parola hatalı"; adres "/login" kalır
 *
 * Tarayıcıyı açma/kapatma, giriş ve yavaş mod: E2ETestBase.
 */
class LoginE2ETest extends E2ETestBase {

    private static final String EMAIL = "emre.yalcin@itops.local";
    private static final By ERROR_BOX = By.cssSelector("[role='alert']");
    private static final By HEADING = By.tagName("h1");

    @Test
    void k1_shouldOpenHomePageWithCorrectPassword() {
        login(EMAIL, PASSWORD);

        wait.until(ExpectedConditions.urlToBe(APP_URL + "/"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(HEADING, "Merhaba"));
        pauseForViewer();
        assertEquals("Merhaba, Emre", driver.findElement(HEADING).getText());
    }

    @Test
    void k2_shouldShowErrorAndStayOnLoginPageWithWrongPassword() {
        login(EMAIL, "Yanlis-Parola-1");

        WebElement error = wait.until(ExpectedConditions.visibilityOfElementLocated(ERROR_BOX));
        pauseForViewer();
        assertTrue(error.getText().contains("E-posta veya parola hatalı"));
        assertEquals(APP_URL + "/login", driver.getCurrentUrl());
    }
}
