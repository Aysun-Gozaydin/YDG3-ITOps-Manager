package com.itops.manager.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.TestSecrets;
import jakarta.persistence.EntityManager;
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

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Hafta 7: entegrasyon testi (API + gerçek PostgreSQL, YALNIZCA iots_manager_test). Konu: destek talebi açma.
 *
 * Gereksinim (CLAUDE.md §2, §3, §7c): talep bir cihaza bağlanabilir, zorunlu değildir; çalışan öncelik belirleyemez;
 * çalışan talebe yalnızca kendine zimmetli cihazı bağlar. BT personeli öncelik verebilir.
 *
 *   Kural | Kim        | İstek (POST /tickets)            | Beklenen HTTP                                       | Beklenen veri (DB'den)
 *   K1    | Çalışan A  | öncelik yok, kendi cihazı        | 201                                                 | talep eden A, cihaz bağlı, öncelik MEDIUM
 *   K2    | Çalışan A  | öncelik HIGH                     | 403 "Öncelik yalnızca BT personeli tarafından ..."  | A'nın talebi yok
 *   K3    | Çalışan A  | B'ye zimmetli cihaz              | 403 "Talebe yalnızca size zimmetli bir cihazı ..."  | A'nın talebi yok
 *   K4    | BT         | öncelik HIGH, cihaz yok          | 201                                                 | öncelik HIGH, asset_id boş
 *
 * K1'deki MEDIUM gereksinim belgelerinde yazılı değil; kaynağı veritabanı tasarımı: database/01_schema.sql,
 * support_tickets.priority DEFAULT 'MEDIUM'.
 * Bu uca her rol erişir (Spring Security reddetmez). K2 ve K3'teki 403'ü Service verir; mesajlar bunu gösterir
 * (Spring Security'nin mesajı "Bu işlem için yetkiniz yok"tur, bkz. AccessApiTest.k3).
 * @Transactional: test bitince yazılan her şey geri alınır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TicketCreateApiTest {

    private static final String EMAIL_A = "talep.acan.a@itops.local";
    private static final String EMAIL_B = "talep.acan.b@itops.local";
    private static final String IT_EMAIL = "talep.acan.bt@itops.local";
    private static final String PASSWORD = "Test-Parola-1";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;

    private int employeeA;
    private int ownAsset;      // A'ya zimmetli
    private int othersAsset;   // B'ye zimmetli

    @BeforeEach
    void setUp() {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertEquals("iots_manager_test", jdbc.queryForObject("SELECT current_database()", String.class));

        int departmentId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('Talep Açma Dept') RETURNING department_id", Integer.class);
        int categoryId = jdbc.queryForObject(
                "INSERT INTO asset_categories (name, spec_type) VALUES ('Talep Açma Laptop', 'COMPUTER') "
                        + "RETURNING category_id", Integer.class);

        employeeA = employee(departmentId, EMAIL_A);
        int employeeB = employee(departmentId, EMAIL_B);
        int itEmployee = employee(departmentId, IT_EMAIL);
        user(employeeA, "EMPLOYEE");
        user(itEmployee, "IT_STAFF");

        ownAsset = asset(categoryId, "TCA-1");
        othersAsset = asset(categoryId, "TCA-2");
        // Uygulamanın kullandığı fonksiyonla zimmet; trigger cihazı ASSIGNED yapar.
        jdbc.queryForObject("SELECT fn_assign_asset(?, ?, ?)", Integer.class, ownAsset, employeeA, itEmployee);
        jdbc.queryForObject("SELECT fn_assign_asset(?, ?, ?)", Integer.class, othersAsset, employeeB, itEmployee);
    }

    @Test
    void k1_shouldCreateTicketWithOwnAssetAndMediumPriority() throws Exception {
        MockHttpServletResponse response = createTicket(EMAIL_A, null, ownAsset);

        assertEquals(201, response.getStatus());
        Map<String, Object> row = ticketRow(response);
        assertEquals(employeeA, row.get("requester_id"));
        assertEquals(ownAsset, row.get("asset_id"));
        assertEquals("MEDIUM", row.get("priority"));
    }

    @Test
    void k2_shouldReturn403AndCreateNoTicketWhenEmployeeSetsPriority() throws Exception {
        MockHttpServletResponse response = createTicket(EMAIL_A, "HIGH", null);

        assertEquals(403, response.getStatus());
        assertTrue(message(response).contains("Öncelik yalnızca BT personeli tarafından belirlenir"));
        assertEquals(0, ticketsOf(employeeA));
    }

    @Test
    void k3_shouldReturn403AndCreateNoTicketWhenEmployeeLinksOthersAsset() throws Exception {
        MockHttpServletResponse response = createTicket(EMAIL_A, null, othersAsset);

        assertEquals(403, response.getStatus());
        assertTrue(message(response).contains("Talebe yalnızca size zimmetli bir cihazı bağlayabilirsiniz"));
        assertEquals(0, ticketsOf(employeeA));
    }

    @Test
    void k4_shouldCreateTicketWithHighPriorityAndNoAssetForItStaff() throws Exception {
        MockHttpServletResponse response = createTicket(IT_EMAIL, "HIGH", null);

        assertEquals(201, response.getStatus());
        Map<String, Object> row = ticketRow(response);
        assertEquals("HIGH", row.get("priority"));
        assertNull(row.get("asset_id"));
    }

    /** POST /api/v1/tickets; priority veya assetId null ise alan gönderilmez. */
    private MockHttpServletResponse createTicket(String email, String priority, Integer assetId) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Ekran titriyor");
        if (priority != null) {
            body.put("priority", priority);
        }
        if (assetId != null) {
            body.put("assetId", assetId);
        }
        return mvc.perform(post("/api/v1/tickets")
                        .header("Authorization", "Bearer " + loginToken(email))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn().getResponse();
    }

    private Map<String, Object> ticketRow(MockHttpServletResponse response) throws Exception {
        int ticketId = json.readTree(response.getContentAsString()).get("ticket").get("ticketId").asInt();
        return jdbc.queryForMap(
                "SELECT requester_id, asset_id, priority FROM support_tickets WHERE ticket_id = ?", ticketId);
    }

    /** Bellekte bekleyen bir kayıt varsa DB'ye yazılsın; yoksa JDBC sorgusu onu görmez ve test yanlışlıkla geçer. */
    private int ticketsOf(int requesterId) {
        em.flush();
        return jdbc.queryForObject("SELECT count(*) FROM support_tickets WHERE requester_id = ?", Integer.class, requesterId);
    }

    private String message(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString()).get("message").asText();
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
                + "VALUES (?, 'Talep', 'Açan', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, departmentId, email);
    }

    private void user(int employeeId, String role) {
        jdbc.update("INSERT INTO users (employee_id, password_hash, role, account_status) "
                + "VALUES (?, ?, ?, 'ACTIVE')", employeeId, encoder.encode(PASSWORD), role);
    }

    private int asset(int categoryId, String tag) {
        return jdbc.queryForObject("INSERT INTO assets (asset_tag, category_id, spec_type, brand, model) "
                + "VALUES (?, ?, 'COMPUTER', 'Dell', 'Latitude') RETURNING asset_id", Integer.class, tag, categoryId);
    }
}
