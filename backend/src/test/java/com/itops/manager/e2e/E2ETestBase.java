package com.itops.manager.e2e;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * E2E testlerinin ortak kısmı: tarayıcıyı açma/kapatma, giriş yapma ve yavaş izleme modu.
 * Tarayıcı Docker'daki "browser" servisidir; siteyi compose ağında http://web adresinden açar.
 *
 * Ortam değişkenleri:
 *   E2E_PASSWORD  e2e.* kullanıcılarının parolası (zorunlu)
 *   E2E_SLOW_MS   yavaş izleme modu, adım başına bekleme (ms). Varsayılan 0: Jenkins'te ve normal çalıştırmada beklenmez.
 *   SELENIUM_URL  varsayılan http://localhost:14444
 *   APP_URL       varsayılan http://web
 */
abstract class E2ETestBase {

    static final String APP_URL = env("APP_URL", "http://web");
    static final String PASSWORD = System.getenv("E2E_PASSWORD");
    private static final String SELENIUM_URL = env("SELENIUM_URL", "http://localhost:14444");
    private static final long SLOW_MS = Long.parseLong(env("E2E_SLOW_MS", "0"));

    static final By EMAIL_INPUT = By.cssSelector("input[name='email']");
    static final By PASSWORD_INPUT = By.cssSelector("input[name='password']");
    static final By SUBMIT = By.cssSelector("button[type='submit']");

    WebDriver driver;
    WebDriverWait wait;

    // Test kalırsa ekran görüntüsü target/e2e-screenshots altına kaydedilir.
    @RegisterExtension
    final ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> driver);

    @BeforeAll
    static void checkPassword() {
        assertNotNull(PASSWORD, "E2E_PASSWORD ortam değişkeni tanımlı olmalı");
    }

    @BeforeEach
    void openLoginPage() throws Exception {
        // Pencere sanal ekranı (1280x800) tam kaplar: masaüstü görünümü.
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--start-maximized");
        // Her test yeni bir tarayıcı oturumu açar; önceki testin token'ı kalmaz.
        driver = new RemoteWebDriver(URI.create(SELENIUM_URL).toURL(), options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.get(APP_URL + "/login");
        wait.until(ExpectedConditions.visibilityOfElementLocated(EMAIL_INPUT));
    }

    @AfterEach
    void closeBrowser() {
        if (driver != null) {
            driver.quit();
        }
    }

    /** Giriş formunu doldurup gönderir; yavaş modda her adımdan sonra durur. */
    void login(String email, String password) {
        type(EMAIL_INPUT, email);
        pauseForViewer();
        type(PASSWORD_INPUT, password);
        pauseForViewer();
        wait.until(ExpectedConditions.elementToBeClickable(SUBMIT)).click();
        pauseForViewer();
    }

    /** Öğe tıklanabilir olunca tıklar; yavaş modda sonra durur. */
    void click(By target) {
        wait.until(ExpectedConditions.elementToBeClickable(target)).click();
        pauseForViewer();
    }

    /** Kullanıcı menüsünden çıkış yapar ve giriş sayfasını bekler. */
    void logout() {
        click(By.cssSelector("[data-testid='user-menu']"));
        click(By.cssSelector("[data-testid='logout']"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(EMAIL_INPUT));
    }

    /**
     * Kutu görünür olunca yazıyı yazar; yavaş modda harf harf. Sayfalar lazy yüklendiği için kutu
     * tıklamadan hemen sonra henüz olmayabilir; click() gibi burada da WebDriverWait ile beklenir.
     */
    void type(By field, String text) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(field));
        if (SLOW_MS == 0) {
            element.sendKeys(text);
            return;
        }
        for (char c : text.toCharArray()) {
            element.sendKeys(String.valueOf(c));
            sleep(60);
        }
    }

    /**
     * Yalnızca izlemek için: yavaş modda E2E_SLOW_MS kadar durur, normalde hiç beklemez.
     * Sayfanın hazır olmasını beklemek bu metodun işi değildir; o hâlâ WebDriverWait ile yapılır.
     */
    void pauseForViewer() {
        if (SLOW_MS > 0) {
            sleep(SLOW_MS);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
