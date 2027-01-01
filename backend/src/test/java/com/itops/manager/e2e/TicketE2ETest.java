package com.itops.manager.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hafta 8: E2E testi (Selenium). Öncelik 2: destek talebi.
 * Uygulama ve tarayıcı docker compose ile açık olmalıdır. Çalıştırma:
 *   mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify
 * Canlı izleme: http://localhost:17900/?autoconnect=1&resize=scale  (yavaş mod için E2E_SLOW_MS=800)
 *
 * Gereksinim: Talep kapatılırken kapanış açıklaması zorunludur; çalışan kendi talebinin durumunu ve çözümünü görür.
 *
 *   Kural | Verilen                        | Ne zaman                                            | O hâlde
 *   K1    | Emre ve Derya hesapları aktif  | çalışan benzersiz başlıklı talep açar ve çıkar;     | çalışan yeniden girince aynı talebi "Kapalı"
 *         |                                | BT talebi bulur, açıklamayla kapatır ve çıkar       | ve BT'nin yazdığı açıklamayla görür
 *
 * title değişkeni baştan sona izlenir: talep açma, BT'nin araması, çalışanın araması.
 * Listeler başlıkla süzüldüğü için önceki çalıştırmalardan kalan talepler sonucu etkilemez.
 */
class TicketE2ETest extends E2ETestBase {

    private static final String IT_EMAIL = "derya.kocak@itops.local";
    private static final String EMPLOYEE_EMAIL = "emre.yalcin@itops.local";
    private static final String NOTE = "Yazıcı sürücüsü yeniden kuruldu, deneme çıktısı alındı.";

    private static final By TICKETS_LINK = By.cssSelector("a[href='/tickets']");
    private static final By SEARCH = By.cssSelector("[data-testid='ticket-search']");
    private static final By CLOSE_DRAWER = By.cssSelector("[role='dialog'] button[aria-label='Kapat']");
    private static final By RESOLUTION_NOTE = By.cssSelector("[data-testid='resolution-note']");

    @Test
    void k1_shouldShowClosedTicketWithNoteToEmployee() {
        String title = "3. kat yazıcısı çıktı vermiyor (" + uniqueStamp() + ")";

        // Ne zaman (1): çalışan talep açar ve çıkar.
        login(EMPLOYEE_EMAIL, PASSWORD);
        click(TICKETS_LINK);
        click(By.cssSelector("[data-testid='new-ticket']"));
        type(By.cssSelector("[data-testid='ticket-title']"), title);
        click(By.cssSelector("button[type='submit'][form='ticket-form']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[role='dialog'] h2"), title));
        click(CLOSE_DRAWER);
        logout();

        // Ne zaman (2): BT personeli talebi bulur, açıklama yazarak kapatır ve çıkar.
        login(IT_EMAIL, PASSWORD);
        click(TICKETS_LINK);
        click(By.cssSelector("[data-testid='tab-all']"));    // yeni talep atanmamış; "Bana atanan"da görünmez
        type(SEARCH, title);
        click(row(title));
        click(By.cssSelector("[data-testid='ticket-action-CLOSED']"));
        type(By.cssSelector("[data-testid='close-note']"), NOTE);
        click(By.cssSelector("[data-testid='close-confirm']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(RESOLUTION_NOTE, NOTE));
        pauseForViewer();
        click(CLOSE_DRAWER);
        logout();

        // O hâlde: çalışan aynı talebi kapalı ve BT'nin açıklamasıyla görür.
        login(EMPLOYEE_EMAIL, PASSWORD);
        click(TICKETS_LINK);
        type(SEARCH, title);
        wait.until(ExpectedConditions.visibilityOfElementLocated(row(title)));
        List<WebElement> rows = driver.findElements(row(title));
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).getText().contains("Kapalı"));

        click(row(title));
        String note = wait.until(ExpectedConditions.visibilityOfElementLocated(RESOLUTION_NOTE)).getText();
        pauseForViewer();
        assertEquals(NOTE, note);
    }

    /** Talep listesinde başlığı içeren satır. */
    private static By row(String title) {
        return By.xpath("//table//tbody//tr[contains(., '" + title + "')]");
    }
}
