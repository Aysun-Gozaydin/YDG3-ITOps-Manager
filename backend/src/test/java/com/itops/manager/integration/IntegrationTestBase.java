package com.itops.manager.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.TestSecrets;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Entegrasyon testlerinin ortak tabanı: YALNIZCA iots_manager_test (yanlış DB'de hemen durur).
 * Her test @Transactional: test bitince tüm değişiklikler geri alınır.
 * Hazir veri: 1 departman, 1 kategori (COMPUTER), ADMIN + 2 IT_STAFF + 2 EMPLOYEE (hepsi ACTIVE).
 * Not: COMMIT olmadığı için ertelenmiş tutarlılık trigger'i (ctrg_*) bu testlerde çalışmaz.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
abstract class IntegrationTestBase {

    static final String PW = "Test-Parola-1";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;

    int deptId;
    int categoryId;
    int adminEmp, itEmp, it2Emp, empA, empB;
    String admin, it, it2, userA, userB;

    @BeforeEach
    void baseSetUp() throws Exception {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("iots_manager_test");
        String p = getClass().getSimpleName().toLowerCase().substring(0, 6);
        deptId = jdbc.queryForObject("INSERT INTO departments (name) VALUES (?) RETURNING department_id",
                Integer.class, "IT-" + p + "-Dept");
        categoryId = jdbc.queryForObject("INSERT INTO asset_categories (name, spec_type) VALUES (?, 'COMPUTER') "
                + "RETURNING category_id", Integer.class, "IT-" + p + "-Laptop");
        adminEmp = employee(p + ".admin@itops.local", "Ali", "Yonetici");
        itEmp = employee(p + ".bt1@itops.local", "Elif", "Teknik");
        it2Emp = employee(p + ".bt2@itops.local", "Mert", "Teknik");
        empA = employee(p + ".a@itops.local", "Ayse", "Calisan");
        empB = employee(p + ".b@itops.local", "Burak", "Calisan");
        int adminUser = user(adminEmp, "ADMIN", null);
        user(itEmp, "IT_STAFF", adminUser);
        user(it2Emp, "IT_STAFF", adminUser);
        user(empA, "EMPLOYEE", adminUser);
        user(empB, "EMPLOYEE", adminUser);
        admin = token(p + ".admin@itops.local");
        it = token(p + ".bt1@itops.local");
        it2 = token(p + ".bt2@itops.local");
        userA = token(p + ".a@itops.local");
        userB = token(p + ".b@itops.local");
    }

    int employee(String email, String first, String last) {
        return jdbc.queryForObject("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (?, ?, ?, ?, CURRENT_DATE) RETURNING employee_id", Integer.class, deptId, first, last, email);
    }

    int user(int employeeId, String role, Integer approvedBy) {
        return jdbc.queryForObject("INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at) "
                        + "VALUES (?, ?, ?, 'ACTIVE', ?, CASE WHEN ?::int IS NULL THEN NULL ELSE now() END) RETURNING user_id",
                Integer.class, employeeId, encoder.encode(PW), role, approvedBy, approvedBy);
    }

    String token(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PW))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }

    ResultActions as(String token, MockHttpServletRequestBuilder req, String body) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : body));
    }

    ResultActions as(String token, MockHttpServletRequestBuilder req) throws Exception {
        return as(token, req, null);
    }

    JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    String body(Object o) throws Exception {
        return json.writeValueAsString(o);
    }

    void refresh() {
        em.flush();
        em.clear();
    }

    /** API ile AVAILABLE cihaz oluşturur. */
    int newAsset(String tag) throws Exception {
        return read(as(admin, post("/api/v1/assets"), "{\"assetTag\":\"" + tag + "\",\"categoryId\":" + categoryId
                + ",\"brand\":\"Dell\",\"model\":\"Latitude\",\"purchasePrice\":1200}")
                .andExpect(status().isCreated())).get("assetId").asInt();
    }

    /**
     * Yalnızca BU testin transaction'inda yazılan audit satırları (created_at DEFAULT now() ve now()
     * transaction boyunca sabit). audit_logs silinemediği için test DB'de önceki kalıcı satırlar olabilir.
     */
    long auditCount(String entityType, String action) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type = ? AND action = ? "
                + "AND created_at = now()", Long.class, entityType, action);
    }
}
