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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cihaz modülü: gerçek PostgreSQL (YALNIZCA iots_manager_test), gerçek trigger/CHECK'ler, audit_logs JSONB.
 * Her test @Transactional: test bitince TUM değişiklikler geri alınır.
 * Not: COMMIT olmadığı için ertelenmiş (DEFERRED) tutarlılık trigger'i burada çalışmaz;
 * o kurallar database/tests/vize_db_tests.sql ile test edilir.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssetIntegrationTest {

    private static final String ADMIN_EMAIL = "as.admin@itops.local";
    private static final String IT_EMAIL = "as.bt@itops.local";
    private static final String EMP_EMAIL = "as.calisan@itops.local";
    private static final String PW = "Test-Parola-1";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;

    private int deptId;
    private int categoryId;
    private int itEmpId;
    private int empId;
    private int itUserId;

    @BeforeEach
    void setUp() {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("iots_manager_test");

        deptId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('AS Test Departmanı') RETURNING department_id", Integer.class);
        categoryId = jdbc.queryForObject("INSERT INTO asset_categories (name, spec_type) "
                + "VALUES ('AS Dizüstü', 'COMPUTER') RETURNING category_id", Integer.class);
        int adminEmpId = employee(ADMIN_EMAIL);
        itEmpId = employee(IT_EMAIL);
        empId = employee(EMP_EMAIL);
        int adminId = user(adminEmpId, "ADMIN", null);
        itUserId = user(itEmpId, "IT_STAFF", adminId);
        user(empId, "EMPLOYEE", adminId);
    }

    private int employee(String email) {
        return jdbc.queryForObject("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (?, 'Test', 'Kisi', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, deptId, email);
    }

    private int user(int employeeId, String role, Integer approvedBy) {
        return jdbc.queryForObject("INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at) "
                        + "VALUES (?, ?, ?, 'ACTIVE', ?, CASE WHEN ?::int IS NULL THEN NULL ELSE now() END) RETURNING user_id",
                Integer.class, employeeId, encoder.encode(PW), role, approvedBy, approvedBy);
    }

    private void refresh() {
        em.flush();
        em.clear();
    }

    private String token(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PW))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder req, String body) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : body));
    }

    private int createAsset(String token, String tag) throws Exception {
        String body = as(token, post("/api/v1/assets"), "{\"assetTag\":\"" + tag + "\",\"categoryId\":" + categoryId
                + ",\"brand\":\"Dell\",\"model\":\"Latitude 5440\",\"serialNumber\":\"SN-" + tag + "\","
                + "\"purchasePrice\":1500,\"warrantyStartDate\":\"2025-01-01\",\"warrantyEndDate\":\"2027-01-01\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("assetId").asInt();
    }

    /** Zimmet modülü henüz yok: aktif zimmet SQL ile açılır (trigger'lar cihazı ASSIGNED yapar). */
    private void assignViaSql(int assetId, int employeeId) {
        refresh();
        jdbc.update("INSERT INTO assignments (asset_id, employee_id, assigned_by_id) VALUES (?, ?, ?)",
                assetId, employeeId, itEmpId);
    }

    // ------------------------------------------------------------------

    @Test
    void itStaffCreatesAssetAndAuditRowIsWrittenAsJsonb() throws Exception {
        String it = token(IT_EMAIL);
        int assetId = createAsset(it, "AS-LT-1");

        as(it, get("/api/v1/assets/" + assetId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specType").value("COMPUTER"))     // kategoriden kopyalandı
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        refresh();
        assertThat(jdbc.queryForObject("SELECT purchase_price::text FROM assets WHERE asset_id = ?", String.class, assetId))
                .isEqualTo("1500.00");
        Map<String, Object> audit = jdbc.queryForMap("SELECT actor_user_id, action, new_values->>'assetTag' AS tag, "
                + "old_values IS NULL AS no_old FROM audit_logs WHERE entity_type = 'assets' AND entity_id = ?", assetId);
        assertThat(audit.get("actor_user_id")).isEqualTo(itUserId);
        assertThat(audit.get("action")).isEqualTo("CREATE");
        assertThat(audit.get("tag")).isEqualTo("AS-LT-1");
        assertThat(audit.get("no_old")).isEqualTo(true);
    }

    @Test
    void duplicateTagAndSerialGive409() throws Exception {
        String it = token(IT_EMAIL);
        createAsset(it, "AS-LT-2");
        as(it, post("/api/v1/assets"), "{\"assetTag\":\"AS-LT-2\",\"categoryId\":" + categoryId
                + ",\"brand\":\"Dell\",\"model\":\"X\"}")
                .andExpect(status().isConflict());
        as(it, post("/api/v1/assets"), "{\"assetTag\":\"AS-LT-3\",\"categoryId\":" + categoryId
                + ",\"brand\":\"Dell\",\"model\":\"X\",\"serialNumber\":\"SN-AS-LT-2\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void employeeSeesOnlyOwnAssignedAssetWithoutPrice() throws Exception {
        String it = token(IT_EMAIL);
        int mine = createAsset(it, "AS-LT-4");
        int other = createAsset(it, "AS-LT-5");
        assignViaSql(mine, empId);

        String emp = token(EMP_EMAIL);
        as(emp, get("/api/v1/assets/" + mine), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.purchasePrice").value(nullValue()));
        as(emp, get("/api/v1/assets/" + other), null).andExpect(status().isForbidden());
        as(emp, get("/api/v1/assets/my"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].assetId").value(mine));
        as(emp, get("/api/v1/assets"), null).andExpect(status().isForbidden());
    }

    @Test
    void manualStatusRulesAndRetiredIsFinal() throws Exception {
        String it = token(IT_EMAIL);
        int assetId = createAsset(it, "AS-LT-6");

        as(it, patch("/api/v1/assets/" + assetId + "/status"), "{\"status\":\"ASSIGNED\"}")
                .andExpect(status().isBadRequest());
        as(it, patch("/api/v1/assets/" + assetId + "/status"), "{\"status\":\"FAULTY\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAULTY"));
        as(it, patch("/api/v1/assets/" + assetId + "/status"), "{\"status\":\"RETIRED\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
        as(it, patch("/api/v1/assets/" + assetId + "/status"), "{\"status\":\"AVAILABLE\"}")
                .andExpect(status().isConflict());

        refresh();
        List<String> changes = jdbc.queryForList("SELECT old_values->>'status' || '>' || (new_values->>'status') "
                + "FROM audit_logs WHERE entity_type = 'assets' AND entity_id = ? AND action = 'STATUS_CHANGE' "
                + "ORDER BY audit_id", String.class, assetId);
        assertThat(changes).containsExactly("AVAILABLE>FAULTY", "FAULTY>RETIRED");
    }

    @Test
    void assignedAssetCannotBeChangedManuallyOrMadeShared() throws Exception {
        String it = token(IT_EMAIL);
        int assetId = createAsset(it, "AS-LT-7");
        assignViaSql(assetId, empId);

        as(it, patch("/api/v1/assets/" + assetId + "/status"), "{\"status\":\"FAULTY\"}")
                .andExpect(status().isConflict());
        as(it, put("/api/v1/assets/" + assetId), "{\"assetTag\":\"AS-LT-7\",\"departmentId\":" + deptId
                + ",\"brand\":\"Dell\",\"model\":\"X\",\"physicalCondition\":\"GOOD\"}")
                .andExpect(status().isConflict());

        // Aktif zimmet devam ederken normal güncelleme status'u değiştirmez.
        as(it, put("/api/v1/assets/" + assetId), "{\"assetTag\":\"AS-LT-7\",\"brand\":\"Dell\",\"model\":\"Y\","
                + "\"physicalCondition\":\"FAIR\"}")
                .andExpect(status().isOk());
        refresh();
        assertThat(jdbc.queryForObject("SELECT status FROM assets WHERE asset_id = ?", String.class, assetId))
                .isEqualTo("ASSIGNED");
    }
}
