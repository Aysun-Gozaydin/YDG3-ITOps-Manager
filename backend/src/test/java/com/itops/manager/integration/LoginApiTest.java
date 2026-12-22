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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Hafta 7: entegrasyon testi (API + gerçek PostgreSQL, YALNIZCA iots_manager_test).
 *
 * MockMvc, gerçek bir sunucu açmadan HTTP isteğini uygulamaya verir; istek güvenlik filtrelerinden,
 * Controller'dan, Service'ten ve Repository'den geçip gerçek veritabanına ulaşır.
 *
 * Gereksinim: aktif kullanıcı doğru parolayla giriş yapınca 200 ve token alır; yanlış parolada 401 alır, token almaz.
 * (5 hatalı girişte kilit kuralı burada değil, LoginLockTest'te sınanır.)
 *
 *   Kural | Kullanıcı          | Parola | Beklenen HTTP | Beklenen cevap
 *   K1    | EMPLOYEE, ACTIVE   | Doğru  | 200           | accessToken var, tokenType = Bearer
 *   K2    | Aynı kullanıcı     | Yanlış | 401           | accessToken yok
 *
 * @Transactional: test bitince yazılan her şey geri alınır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginApiTest {

    private static final String EMAIL = "login.api@itops.local";
    private static final String CORRECT = "Dogru-Parola-1";
    private static final String WRONG = "Yanlis-Parola";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    @BeforeEach
    void setUp() {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertEquals("iots_manager_test", jdbc.queryForObject("SELECT current_database()", String.class));

        int departmentId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('Login API Dept') RETURNING department_id", Integer.class);
        int employeeId = jdbc.queryForObject(
                "INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                        + "VALUES (?, 'Login', 'Test', ?, CURRENT_DATE) RETURNING employee_id",
                Integer.class, departmentId, EMAIL);
        jdbc.update("INSERT INTO users (employee_id, password_hash, role, account_status) "
                + "VALUES (?, ?, 'EMPLOYEE', 'ACTIVE')", employeeId, encoder.encode(CORRECT));
    }

    @Test
    void k1_shouldReturn200AndTokenForCorrectPassword() throws Exception {
        MockHttpServletResponse response = login(CORRECT);

        assertEquals(200, response.getStatus());
        JsonNode body = json.readTree(response.getContentAsString());
        assertTrue(body.has("accessToken"));
        assertFalse(body.get("accessToken").asText().isBlank());
        assertEquals("Bearer", body.get("tokenType").asText());
    }

    @Test
    void k2_shouldReturn401WithoutTokenForWrongPassword() throws Exception {
        MockHttpServletResponse response = login(WRONG);

        assertEquals(401, response.getStatus());
        JsonNode body = json.readTree(response.getContentAsString());
        assertFalse(body.has("accessToken"));
    }

    /** POST /api/v1/auth/login isteğini gönderir. */
    private MockHttpServletResponse login(String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", EMAIL, "password", password))))
                .andReturn().getResponse();
    }
}
