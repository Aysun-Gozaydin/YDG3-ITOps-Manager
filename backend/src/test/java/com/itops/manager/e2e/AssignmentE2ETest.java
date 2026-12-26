package com.itops.manager.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Hafta 8: E2E testi (Selenium). Öncelik 1: zimmet.
 * Uygulama ve tarayıcı docker compose ile açık olmalıdır. Çalıştırma:
 *   mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify
 * Canlı izleme: http://localhost:17900/?autoconnect=1&resize=scale  (yavaş mod için E2E_SLOW_MS=800)
 *
 * Gereksinim: BT personeli boştaki cihazı çalışana zimmetler; çalışan cihazı kendi listesinde görür.
 *
 *   Kural | Verilen                                   | Ne zaman                                           | O hâlde
 *   K1    | boşta, kişisel, benzersiz etiketli cihaz  | e2e.bt Zimmetler sayfasındaki sihirbazla cihazı     | e2e.calisan giriş yapınca Cihazlarım'da
 *         | (hazırlıkta API ile oluşturulur)          | e2e.calisan'a zimmetler ve çıkış yapar             | aynı etiketli cihazı görür
 *
 * assetTag değişkeni baştan sona izlenir: oluşturma, sihirbazda arama ve seçim, Zimmetler listesi, çalışanın kartı.
 * Etiket her çalıştırmada benzersiz olduğu için test tekrar tekrar çalışabilir.
 */
class AssignmentE2ETest extends E2ETestBase {

    private static final String API_URL = System.getenv().getOrDefault("API_URL", "http://localhost:18080");
    private static final String IT_EMAIL = "e2e.bt@itops.local";
    private static final String EMPLOYEE_EMAIL = "e2e.calisan@itops.local";
    private static final String LAPTOP_CATEGORY = "Dizüstü Bilgisayar";   // sunumda kartta anlaşılır görünsün

    private static final By DIALOG_SEARCH = By.cssSelector("[role='dialog'] input[type='search']");
    private static final By WIZARD_NEXT = By.cssSelector("[data-testid='wizard-next']");
    private static final By WIZARD_SUBMIT = By.cssSelector("[data-testid='wizard-submit']");

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private String assetTag;

    /** Hazırlık (tarayıcısız): API ile boşta, kişisel ve benzersiz etiketli bir cihaz oluşturulur. */
    @BeforeEach
    void createAsset() throws Exception {
        assetTag = "E2E-" + System.currentTimeMillis();
        String token = apiPost("/api/v1/auth/login", Map.of("email", IT_EMAIL, "password", PASSWORD), null, 200)
                .get("accessToken").asText();
        int categoryId = categoryId(apiGet("/api/v1/asset-categories", token), LAPTOP_CATEGORY);
        apiPost("/api/v1/assets", Map.of("assetTag", assetTag, "categoryId", categoryId,
                "brand", "E2E", "model", "Selenium"), token, 201);
    }

    @Test
    void k1_shouldShowAssignedAssetInEmployeesList() {
        // Ne zaman: BT personeli sihirbazla zimmetler ve çıkış yapar.
        login(IT_EMAIL, PASSWORD);
        wait.until(ExpectedConditions.urlToBe(APP_URL + "/"));
        click(By.cssSelector("a[href='/assignments']"));
        click(By.cssSelector("[data-testid='new-assignment']"));

        type(DIALOG_SEARCH, assetTag);                       // adım 1: cihaz
        click(option(assetTag));
        click(WIZARD_NEXT);
        type(DIALOG_SEARCH, EMPLOYEE_EMAIL);                 // adım 2: çalışan
        click(option(EMPLOYEE_EMAIL));
        click(WIZARD_NEXT);
        click(WIZARD_SUBMIT);                                // adım 3: kaydet

        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[role='dialog']")));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//table//tr[contains(., '" + assetTag + "')]")));
        pauseForViewer();
        logout();

        // O hâlde: çalışan aynı etiketli cihazı kendi listesinde görür.
        login(EMPLOYEE_EMAIL, PASSWORD);
        wait.until(ExpectedConditions.urlToBe(APP_URL + "/"));
        click(By.cssSelector("a[href='/my/assets']"));

        By myCard = By.xpath("//*[@data-testid='my-asset-card'][contains(., '" + assetTag + "')]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(myCard));
        pauseForViewer();
        List<WebElement> cards = driver.findElements(myCard);
        assertEquals(1, cards.size());
        assertTrue(cards.get(0).getText().contains(assetTag));
    }

    /** Sihirbaz listesinde metni içeren seçeneğin düğmesi. */
    private static By option(String text) {
        return By.xpath("//*[@role='dialog']//*[@role='option'][contains(., '" + text + "')]//button");
    }

    /** Kategoriyi adıyla bulur; yoksa hazırlık açık bir mesajla kalır (başka kategoriye sessizce geçilmez). */
    private static int categoryId(JsonNode categories, String name) {
        for (JsonNode category : categories) {
            if (name.equals(category.get("name").asText())) {
                return category.get("categoryId").asInt();
            }
        }
        return fail(name + " kategorisi yok");
    }

    private JsonNode apiPost(String path, Map<String, Object> body, String token, int expectedStatus) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(API_URL + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expectedStatus, response.statusCode(), "Hazırlık isteği başarısız: POST " + path);
        return json.readTree(response.body());
    }

    private JsonNode apiGet(String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(API_URL + path))
                .header("Authorization", "Bearer " + token).GET().build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), "Hazırlık isteği başarısız: GET " + path);
        return json.readTree(response.body());
    }
}
