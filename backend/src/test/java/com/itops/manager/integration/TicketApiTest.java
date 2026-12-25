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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Hafta 7: entegrasyon testi (API + gerçek PostgreSQL, YALNIZCA iots_manager_test).
 *
 * MockMvc, gerçek bir sunucu açmadan HTTP isteğini uygulamaya verir; istek güvenlik filtrelerinden,
 * Controller'dan, Service'ten ve Repository'den geçip gerçek veritabanına ulaşır.
 *
 * Gereksinim: talep kapatılırken kapanış açıklaması zorunludur; açıklamasız kapatma reddedilir ve talep değişmez.
 *
 *   Kural | Talep durumu | İşlem (IT_STAFF)         | Beklenen HTTP                              | Beklenen veri (DB'den)
 *   K1    | OPEN         | CLOSED yap, açıklama yok | 400, "Kapanış açıklaması zorunludur"       | status = OPEN, resolution_note boş
 *   K2    | OPEN         | CLOSED yap, açıklama var | 200                                        | status = CLOSED, açıklama yazılmış
 *
 * K1'deki ret Service'ten gelir, DB'ye yazılmaz; transaction iptal olmadığı için sonrasında sorgu yapılabilir.
 * @Transactional: test bitince yazılan her şey geri alınır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TicketApiTest {

    private static final String IT_EMAIL = "talep.bt@itops.local";
    private static final String PASSWORD = "Test-Parola-1";
    private static final String NOTE = "Sorun giderildi, kullanıcı onayladı";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;

    private int ticketId;
    private String itToken;

    @BeforeEach
    void setUp() throws Exception {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertEquals("iots_manager_test", jdbc.queryForObject("SELECT current_database()", String.class));

        int departmentId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('Talep API Dept') RETURNING department_id", Integer.class);
        int requester = employee(departmentId, "talep.calisan@itops.local");
        int itEmployee = employee(departmentId, IT_EMAIL);
        jdbc.update("INSERT INTO users (employee_id, password_hash, role, account_status) "
                + "VALUES (?, ?, 'IT_STAFF', 'ACTIVE')", itEmployee, encoder.encode(PASSWORD));

        ticketId = jdbc.queryForObject(
                "INSERT INTO support_tickets (requester_id, ticket_type, title, updated_by_id) "
                        + "VALUES (?, 'INCIDENT', 'Yazıcı çalışmıyor', ?) RETURNING ticket_id",
                Integer.class, requester, requester);

        itToken = loginToken();
    }

    @Test
    void k1_shouldReturn400AndKeepStatusWhenClosingWithoutNote() throws Exception {
        MockHttpServletResponse response = changeStatus("CLOSED", null);

        assertEquals(400, response.getStatus());
        assertTrue(json.readTree(response.getContentAsString()).get("message").asText()
                .contains("Kapanış açıklaması zorunludur"));

        // Bellekte bekleyen bir değişiklik varsa DB'ye yazılsın; yoksa JDBC sorgusu onu görmez ve test yanlışlıkla geçer.
        em.flush();
        Map<String, Object> row = ticketRow();
        assertEquals("OPEN", row.get("status"));
        assertNull(row.get("resolution_note"));
    }

    @Test
    void k2_shouldCloseTicketWhenNoteIsGiven() throws Exception {
        MockHttpServletResponse response = changeStatus("CLOSED", NOTE);

        assertEquals(200, response.getStatus());
        Map<String, Object> row = ticketRow();
        assertEquals("CLOSED", row.get("status"));
        assertEquals(NOTE, row.get("resolution_note"));
    }

    /** PATCH /api/v1/tickets/{id}/status isteğini BT personelinin token'ıyla gönderir. note = null ise alan gönderilmez. */
    private MockHttpServletResponse changeStatus(String status, String note) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("status", status);
        if (note != null) {
            body.put("note", note);
        }
        return mvc.perform(patch("/api/v1/tickets/" + ticketId + "/status")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn().getResponse();
    }

    private Map<String, Object> ticketRow() {
        return jdbc.queryForMap("SELECT status, resolution_note FROM support_tickets WHERE ticket_id = ?", ticketId);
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
                + "VALUES (?, 'Talep', 'Test', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, departmentId, email);
    }
}
