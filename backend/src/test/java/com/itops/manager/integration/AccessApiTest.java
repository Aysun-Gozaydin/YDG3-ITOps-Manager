package com.itops.manager.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.TestSecrets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Hafta 7: entegrasyon testi (API + gerçek PostgreSQL, YALNIZCA iots_manager_test). Konu: yetki.
 *
 * MockMvc, gerçek bir sunucu açmadan HTTP isteğini uygulamaya verir; istek güvenlik filtrelerinden,
 * Controller'dan, Service'ten ve Repository'den geçip gerçek veritabanına ulaşır.
 *
 * Gereksinim: çalışan kendi cihazlarını görür, başkasının verisini göremez; zimmet yalnızca Admin ve BT personelinin işidir.
 *
 *   Kural | Kim        | İşlem                                   | Beklenen                                                  | Reddeden katman
 *   K1    | Çalışan A  | GET /assets/{kendi cihazı}              | 200, cihaz A'nın cihazı                                   | (ret yok)
 *   K2    | Çalışan B  | GET /assets/{A'nın cihazı}              | 403 "Yalnızca size zimmetli cihazları görebilirsiniz";    | Service (AssetService.get,
 *         |            |                                         | cevapta cihaz bilgisi yok                                 |  satır bazlı görünürlük)
 *   K3    | Çalışan A  | POST /assignments (boştaki cihaz)       | 403 "Bu işlem için yetkiniz yok"; DB'de zimmet oluşmaz,   | Spring Security (rol kuralı;
 *         |            |                                         | cihaz AVAILABLE kalır                                     |  Controller'a hiç ulaşmaz)
 *
 * K2 ve K3 ikisi de 403 döner; farklı mesajlar reddin hangi katmandan geldiğini gösterir.
 * @Transactional: test bitince yazılan her şey geri alınır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccessApiTest {

    private static final String EMAIL_A = "yetki.a@itops.local";
    private static final String EMAIL_B = "yetki.b@itops.local";
    private static final String PASSWORD = "Test-Parola-1";
    private static final String OWN_TAG = "ACC-1";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private int employeeA;
    private int assignedAsset;   // A'ya zimmetli
    private int freeAsset;       // boşta
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() throws Exception {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertEquals("iots_manager_test", jdbc.queryForObject("SELECT current_database()", String.class));

        int departmentId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('Yetki API Dept') RETURNING department_id", Integer.class);
        int categoryId = jdbc.queryForObject(
                "INSERT INTO asset_categories (name, spec_type) VALUES ('Yetki API Laptop', 'COMPUTER') "
                        + "RETURNING category_id", Integer.class);

        int itEmployee = employee(departmentId, "yetki.bt@itops.local");   // yalnızca zimmeti yapan kişi
        employeeA = employee(departmentId, EMAIL_A);
        int employeeB = employee(departmentId, EMAIL_B);
        user(employeeA);
        user(employeeB);

        assignedAsset = asset(categoryId, OWN_TAG);
        freeAsset = asset(categoryId, "ACC-2");
        // Uygulamanın kullandığı fonksiyonla zimmet; trigger cihazı ASSIGNED yapar.
        jdbc.queryForObject("SELECT fn_assign_asset(?, ?, ?)", Integer.class, assignedAsset, employeeA, itEmployee);

        tokenA = loginToken(EMAIL_A);
        tokenB = loginToken(EMAIL_B);
    }

    @Test
    void k1_shouldShowOwnAssetToEmployee() throws Exception {
        MockHttpServletResponse response = getAsset(tokenA, assignedAsset);

        assertEquals(200, response.getStatus());
        JsonNode body = json.readTree(response.getContentAsString());
        assertEquals(assignedAsset, body.get("assetId").asInt());
        assertEquals(OWN_TAG, body.get("assetTag").asText());
    }

    @Test
    void k2_shouldReturn403WithoutAssetDataForOthersAsset() throws Exception {
        MockHttpServletResponse response = getAsset(tokenB, assignedAsset);

        assertEquals(403, response.getStatus());
        String text = response.getContentAsString();
        JsonNode body = json.readTree(text);
        assertEquals("Yalnızca size zimmetli cihazları görebilirsiniz", body.get("message").asText());   // Service reddetti
        assertFalse(body.has("assetId"));
        assertFalse(body.has("assetTag"));
        assertFalse(text.contains(OWN_TAG));
    }

    @Test
    void k3_shouldReturn403AndCreateNoAssignmentWhenEmployeeAssigns() throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/v1/assignments")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("assetId", freeAsset, "employeeId", employeeA))))
                .andReturn().getResponse();

        assertEquals(403, response.getStatus());
        assertTrue(json.readTree(response.getContentAsString()).get("message").asText()
                .contains("Bu işlem için yetkiniz yok"));   // Spring Security reddetti
        // Reddedilen işlem veriyi değiştirmedi.
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM assignments WHERE asset_id = ?", Integer.class, freeAsset));
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "SELECT status FROM assets WHERE asset_id = ?", String.class, freeAsset));
    }

    private MockHttpServletResponse getAsset(String token, int assetId) throws Exception {
        return mvc.perform(get("/api/v1/assets/" + assetId).header("Authorization", "Bearer " + token))
                .andReturn().getResponse();
    }

    private String loginToken(String email) throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andReturn().getResponse();
        assertEquals(200, response.getStatus());
        return json.readTree(response.getContentAsString()).get("accessToken").asText();
    }

    private int employee(int departmentId, String email) {
        return jdbc.queryForObject("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (?, 'Yetki', 'Test', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, departmentId, email);
    }

    private void user(int employeeId) {
        jdbc.update("INSERT INTO users (employee_id, password_hash, role, account_status) "
                + "VALUES (?, ?, 'EMPLOYEE', 'ACTIVE')", employeeId, encoder.encode(PASSWORD));
    }

    private int asset(int categoryId, String tag) {
        return jdbc.queryForObject("INSERT INTO assets (asset_tag, category_id, spec_type, brand, model) "
                + "VALUES (?, ?, 'COMPUTER', 'Dell', 'Latitude') RETURNING asset_id", Integer.class, tag, categoryId);
    }
}
