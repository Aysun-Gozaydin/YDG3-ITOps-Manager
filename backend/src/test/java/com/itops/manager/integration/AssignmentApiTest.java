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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Hafta 7: entegrasyon testi (API + gerçek PostgreSQL, YALNIZCA iots_manager_test).
 *
 * MockMvc, gerçek bir sunucu açmadan HTTP isteğini uygulamaya verir; istek güvenlik filtrelerinden,
 * Controller'dan, Service'ten ve Repository'den geçip gerçek veritabanına (fonksiyon ve trigger'lara) ulaşır.
 *
 * Gereksinim: BT personeli boştaki cihazı çalışana zimmetler, cihaz ASSIGNED olur.
 * Bir cihazın aynı anda en fazla bir aktif zimmeti olur. İade tamamlanınca cihaz otomatik AVAILABLE olur.
 * Devir, iade ile yeni zimmetin tek transaction'da yapılmasıdır.
 *
 *   Kural | Cihaz durumu        | İşlem (IT_STAFF)       | Beklenen
 *   K1    | AVAILABLE           | A'ya zimmet            | 201, cevapta employeeId = A; DB'de cihaz ASSIGNED, aktif zimmet A'ya ait
 *   K2    | A'ya zimmetli       | Aynı cihazı B'ye zimmet| 409, mesaj "yalnızca AVAILABLE" içerir
 *                                                          (pasif çalışan ve ortak cihaz da 409 döner; mesaj doğru sebebi gösterir)
 *   K3    | A'ya zimmetli       | İade (GOOD)            | 200; DB'de cihaz AVAILABLE, cihazın aktif zimmeti 0
 *   K4    | A'ya zimmetli       | B'ye devir             | 201; DB'de A'nın aktif zimmeti 0, B'nin 1, cihazın toplamı 1; cihaz ASSIGNED
 *
 * "Aktif zimmet": assignments satırında returned_at IS NULL.
 * K2'de trigger hatası test transaction'ını iptal eder; bu yüzden 409 kontrolü son adımdır, sonrasında sorgu yapılmaz.
 * @Transactional: test bitince yazılan her şey geri alınır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssignmentApiTest {

    private static final String IT_EMAIL = "zimmet.bt@itops.local";
    private static final String PASSWORD = "Test-Parola-1";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private int employeeA;
    private int employeeB;
    private int assetId;
    private String itToken;

    @BeforeEach
    void setUp() throws Exception {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertEquals("iots_manager_test", jdbc.queryForObject("SELECT current_database()", String.class));

        int departmentId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('Zimmet API Dept') RETURNING department_id", Integer.class);
        int categoryId = jdbc.queryForObject(
                "INSERT INTO asset_categories (name, spec_type) VALUES ('Zimmet API Laptop', 'COMPUTER') "
                        + "RETURNING category_id", Integer.class);

        int itEmployee = employee(departmentId, IT_EMAIL);
        employeeA = employee(departmentId, "zimmet.a@itops.local");
        employeeB = employee(departmentId, "zimmet.b@itops.local");
        jdbc.update("INSERT INTO users (employee_id, password_hash, role, account_status) "
                + "VALUES (?, ?, 'IT_STAFF', 'ACTIVE')", itEmployee, encoder.encode(PASSWORD));

        // Departmansız (kişisel) ve AVAILABLE cihaz: ortak cihaz kişiye zimmetlenemez.
        assetId = jdbc.queryForObject(
                "INSERT INTO assets (asset_tag, category_id, spec_type, brand, model) "
                        + "VALUES ('ZMAPI-1', ?, 'COMPUTER', 'Dell', 'Latitude') RETURNING asset_id",
                Integer.class, categoryId);

        itToken = loginToken();
    }

    @Test
    void k1_shouldAssignAvailableAssetAndMarkItAssigned() throws Exception {
        MockHttpServletResponse response = assign(employeeA);

        assertEquals(201, response.getStatus());
        assertEquals(employeeA, json.readTree(response.getContentAsString()).get("employeeId").asInt());
        assertEquals("ASSIGNED", jdbc.queryForObject(
                "SELECT status FROM assets WHERE asset_id = ?", String.class, assetId));
        assertEquals(employeeA, jdbc.queryForObject(
                "SELECT employee_id FROM assignments WHERE asset_id = ? AND returned_at IS NULL",
                Integer.class, assetId));
    }

    @Test
    void k2_shouldReturn409WhenAssigningAlreadyAssignedAsset() throws Exception {
        assertEquals(201, assign(employeeA).getStatus());   // hazırlık: cihaz A'ya zimmetli

        MockHttpServletResponse response = assign(employeeB);

        // Son adım: trigger hatası transaction'ı iptal etti, bundan sonra sorgu yapılmaz.
        assertEquals(409, response.getStatus());
        JsonNode body = json.readTree(response.getContentAsString());
        assertTrue(body.get("message").asText().contains("yalnızca AVAILABLE"));
    }

    @Test
    void k3_shouldMakeAssetAvailableAfterReturn() throws Exception {
        int assignmentId = assignAndGetId(employeeA);   // hazırlık: cihaz A'ya zimmetli

        MockHttpServletResponse response = postAsIt("/api/v1/assignments/" + assignmentId + "/return",
                Map.of("returnCondition", "GOOD"));

        assertEquals(200, response.getStatus());
        assertEquals("AVAILABLE", assetStatus());
        assertEquals(0, activeAssignments(null));
    }

    @Test
    void k4_shouldMoveAssetFromAToBOnTransfer() throws Exception {
        int assignmentId = assignAndGetId(employeeA);   // hazırlık: cihaz A'ya zimmetli

        MockHttpServletResponse response = postAsIt("/api/v1/assignments/" + assignmentId + "/transfer",
                Map.of("newEmployeeId", employeeB));

        assertEquals(201, response.getStatus());
        assertEquals(0, activeAssignments(employeeA));
        assertEquals(1, activeAssignments(employeeB));
        assertEquals(1, activeAssignments(null));
        assertEquals("ASSIGNED", assetStatus());
    }

    /** Hazırlık: cihazı çalışana zimmetler ve zimmet numarasını döndürür. */
    private int assignAndGetId(int employeeId) throws Exception {
        MockHttpServletResponse response = assign(employeeId);
        assertEquals(201, response.getStatus());
        return json.readTree(response.getContentAsString()).get("assignmentId").asInt();
    }

    /** Cihazın aktif zimmet sayısı; employeeId verilirse yalnızca o çalışanınkiler. */
    private int activeAssignments(Integer employeeId) {
        String sql = "SELECT count(*) FROM assignments WHERE asset_id = ? AND returned_at IS NULL";
        return employeeId == null
                ? jdbc.queryForObject(sql, Integer.class, assetId)
                : jdbc.queryForObject(sql + " AND employee_id = ?", Integer.class, assetId, employeeId);
    }

    private String assetStatus() {
        return jdbc.queryForObject("SELECT status FROM assets WHERE asset_id = ?", String.class, assetId);
    }

    /** POST isteğini BT personelinin token'ıyla gönderir. */
    private MockHttpServletResponse postAsIt(String url, Map<String, Object> body) throws Exception {
        return mvc.perform(post(url)
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn().getResponse();
    }

    /** POST /api/v1/assignments isteğini BT personelinin token'ıyla gönderir. */
    private MockHttpServletResponse assign(int employeeId) throws Exception {
        return mvc.perform(post("/api/v1/assignments")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("assetId", assetId, "employeeId", employeeId))))
                .andReturn().getResponse();
    }

    private String loginToken() throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", IT_EMAIL, "password", PASSWORD))))
                .andReturn().getResponse();
        assertEquals(200, response.getStatus());
        return json.readTree(response.getContentAsString()).get("accessToken").asText();
    }

    private int employee(int departmentId, String email) {
        return jdbc.queryForObject("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (?, 'Zimmet', 'Test', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, departmentId, email);
    }
}
