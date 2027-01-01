package com.itops.manager.e2e;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * E2E testlerinin ortak kısmı: tarayıcıyı açma/kapatma, giriş yapma ve yavaş izleme modu.
 * Varsayılan tarayıcı Docker'daki "browser" servisidir; siteyi compose ağında http://web adresinden açar.
 * E2E_BROWSER=local ile bu bilgisayarda kurulu Google Chrome görünür pencereyle açılır; site http://localhost:15173 olur.
 *
 * Ortam değişkenleri:
 *   E2E_PASSWORD  test kullanıcılarının parolası (docker/db/e2e_users.sql; zorunlu)
 *   E2E_SLOW_MS   yavaş izleme modu, adım başına bekleme (ms). Varsayılan 0: Jenkins'te ve normal çalıştırmada beklenmez.
 *   E2E_BROWSER   docker (varsayılan; Jenkins bunu kullanır) veya local
 *   SELENIUM_URL  varsayılan http://localhost:14444 (yalnızca docker modunda kullanılır)
 *   APP_URL       varsayılan docker modunda http://web, local modunda http://localhost:15173
 */
abstract class E2ETestBase {

    private static final String BROWSER = env("E2E_BROWSER", "docker");
    static final String APP_URL = env("APP_URL", BROWSER.equals("local") ? "http://localhost:15173" : "http://web");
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
        // Her test yeni bir tarayıcı oturumu açar; önceki testin token'ı kalmaz.
        driver = openBrowser();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.get(APP_URL + "/login");
        wait.until(ExpectedConditions.visibilityOfElementLocated(EMAIL_INPUT));
    }

    /** E2E_BROWSER değerine göre Docker'daki Chromium'u veya bu bilgisayardaki Chrome'u açar. */
    private static WebDriver openBrowser() throws Exception {
        ChromeOptions options = new ChromeOptions();
        switch (BROWSER) {
            case "docker" -> {
                // Pencere sanal ekranı (1280x800) tam kaplar: masaüstü görünümü.
                options.addArguments("--start-maximized");
                return new RemoteWebDriver(URI.create(SELENIUM_URL).toURL(), options);
            }
            case "local" -> {
                // Docker'daki sanal ekranla aynı boyut.
                options.addArguments("--window-size=1280,800");
                // Chrome'un parola kaydetme ve sızıntı uyarısı pencereleri testin önüne çıkmasın.
                options.setExperimentalOption("prefs", Map.of(
                        "credentials_enable_service", false,
                        "profile.password_manager_enabled", false,
                        "profile.password_manager_leak_detection", false));
                // user-data-dir verilmez: ChromeDriver her oturumda geçici klasörde boş bir profil açar,
                // kişisel Chrome profili kullanılmaz.
                return new ChromeDriver(options);
            }
            default -> throw new IllegalArgumentException("E2E_BROWSER 'docker' veya 'local' olmalı: " + BROWSER);
        }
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

    /** Her çalıştırmada benzersiz ek (yıl, ay, gün, saat, dakika, saniye): 270101-213541. Bir çalıştırma saniyeler sürdüğü için tekrarlamaz. */
    static String uniqueStamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd-HHmmss"));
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
