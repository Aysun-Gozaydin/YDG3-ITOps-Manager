package com.itops.manager.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.TestSecrets;
import com.itops.manager.exception.ApiException;
import com.itops.manager.exception.DatabaseErrorMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Savepoint;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Departman / çalışan modülü: gerçek PostgreSQL (YALNIZCA iots_manager_test), gerçek trigger/CHECK'ler,
 * tüm güvenlik zinciri. Her test @Transactional: test bitince TUM değişiklikler geri alınır.
 *
 * Not: test süresince tüm MockMvc istekleri aynı Hibernate oturumunu kullanır; JDBC ile okumadan/
 * değiştirmeden önce refresh() çağrılır.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EmployeeDepartmentIntegrationTest {

    private static final String ADMIN_EMAIL = "ed.admin@itops.local";
    private static final String IT_EMAIL = "ed.bt@itops.local";
    private static final String EMP_EMAIL = "ed.calisan@itops.local";
    private static final String OTHER_EMAIL = "ed.diger@itops.local";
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
    private int adminEmpId;
    private int empId;
    private int otherEmpId;
    private int empUserId;

    @BeforeEach
    void setUp() {
        // Güvenlik kilidi: yanlış veritabanına bağlandıysak hiçbir şey yazmadan dur.
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("iots_manager_test");

        deptId = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('ED Test Departmanı') RETURNING department_id", Integer.class);
        adminEmpId = employee(deptId, ADMIN_EMAIL);
        int itEmpId = employee(deptId, IT_EMAIL);
        empId = employee(deptId, EMP_EMAIL);
        otherEmpId = employee(deptId, OTHER_EMAIL);

        int adminId = user(adminEmpId, "ADMIN", null);
        user(itEmpId, "IT_STAFF", adminId);
        empUserId = user(empId, "EMPLOYEE", adminId);
    }

    private int employee(int dept, String email) {
        return jdbc.queryForObject("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (?, 'Test', 'Kisi', ?, CURRENT_DATE) RETURNING employee_id", Integer.class, dept, email);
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

    private ResultActions as(String token, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder req, String body) throws Exception {
        return as(token, req.content(body));
    }

    private int idFrom(ResultActions result, String field) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get(field).asInt();
    }

    // ------------------------------------------------------------------ uçtan uca (ADMIN)

    @Test
    void adminCreatesDepartmentAndEmployeeThenUpdatesWithoutChangingEmail() throws Exception {
        String admin = token(ADMIN_EMAIL);

        int newDept = idFrom(as(admin, post("/api/v1/departments"),
                "{\"name\":\"  ED Muhasebe \",\"description\":\"Mali işler\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("ED Muhasebe"))
                .andExpect(jsonPath("$.active").value(true)), "departmentId");

        int newEmp = idFrom(as(admin, post("/api/v1/employees"),"{\"departmentId\":" + newDept
                        + ",\"firstName\":\"Işıl\",\"lastName\":\"Kaya\",\"email\":\"ED.ISIL@ITOPS.LOCAL\","
                        + "\"hireDate\":\"2024-01-15\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ed.isil@itops.local"))   // Locale.ROOT: ı değil i
                .andExpect(jsonPath("$.departmentName").value("ED Muhasebe")), "employeeId");

        as(admin, get("/api/v1/employees?departmentId=" + newDept))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].employeeId").value(newEmp));

        // Govdede email gönderilse bile değişmez (DTO'da alan yok); departman taşınır.
        as(admin, put("/api/v1/employees/" + newEmp),"{\"departmentId\":" + deptId
                        + ",\"firstName\":\"Işıl\",\"lastName\":\"Demir\",\"phone\":\"0532\",\"jobTitle\":\"Uzman\","
                        + "\"hireDate\":\"2024-02-01\",\"email\":\"baska@itops.local\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Demir"))
                .andExpect(jsonPath("$.departmentId").value(deptId));
        refresh();
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM employees WHERE employee_id = ?", newEmp);
        assertThat(row.get("email")).isEqualTo("ed.isil@itops.local");
        assertThat(row.get("last_name")).isEqualTo("Demir");
        assertThat(row.get("department_id")).isEqualTo(deptId);
        assertThat(row.get("hire_date").toString()).isEqualTo("2024-02-01");
    }

    @Test
    void duplicateDepartmentNameAndEmployeeEmailGive409() throws Exception {
        String admin = token(ADMIN_EMAIL);
        as(admin, post("/api/v1/departments"),"{\"name\":\"ED Test Departmanı\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Bu isimde bir departman zaten var"));
        as(admin, post("/api/v1/employees"),"{\"departmentId\":" + deptId
                        + ",\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"ED.Calisan@itops.local\",\"hireDate\":\"2024-01-15\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Bu e-posta adresi başka bir çalışana kayıtlı"));
        as(admin, post("/api/v1/employees"),"{\"departmentId\":999999"
                        + ",\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"yok@itops.local\",\"hireDate\":\"2024-01-15\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Departman bulunamadı")));
    }

    // ------------------------------------------------------------------ pasifleştirme

    @Test
    void deactivatingEmployeeDisablesAccountAndReactivationDoesNotReopenIt() throws Exception {
        String admin = token(ADMIN_EMAIL);
        String emp = token(EMP_EMAIL);

        as(admin, patch("/api/v1/employees/" + empId + "/status"),"{\"active\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        refresh();
        assertThat(jdbc.queryForObject("SELECT account_status FROM users WHERE user_id = ?", String.class, empUserId))
                .isEqualTo("DISABLED");   // fn_employees_deactivate
        as(emp, get("/api/v1/auth/me")).andExpect(status().isUnauthorized());   // eski token hemen geçersiz

        as(admin, patch("/api/v1/employees/" + empId + "/status"),"{\"active\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        refresh();
        assertThat(jdbc.queryForObject("SELECT account_status FROM users WHERE user_id = ?", String.class, empUserId))
                .isEqualTo("DISABLED");   // hesap ayrıca Admin tarafından açılır
    }

    @Test
    void employeeWithActiveAssignmentCannotBeDeactivated() throws Exception {
        int category = jdbc.queryForObject(
                "INSERT INTO asset_categories (name) VALUES ('ED Test Kategori') RETURNING category_id", Integer.class);
        int asset = jdbc.queryForObject("INSERT INTO assets (asset_tag, category_id, spec_type, brand, model) "
                + "VALUES ('ED-T-1', ?, 'NONE', 'Marka', 'Model') RETURNING asset_id", Integer.class, category);
        jdbc.update("INSERT INTO assignments (asset_id, employee_id, assigned_by_id) VALUES (?, ?, ?)",
                asset, empId, adminEmpId);

        String admin = token(ADMIN_EMAIL);
        as(admin, patch("/api/v1/employees/" + empId + "/status"),"{\"active\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Zimmetli cihazı olan çalışan")));
        refresh();
        assertThat(jdbc.queryForObject("SELECT is_active FROM employees WHERE employee_id = ?", Boolean.class, empId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT account_status FROM users WHERE user_id = ?", String.class, empUserId))
                .isEqualTo("ACTIVE");

        // Son savunma hattı: Service atlanıp doğrudan DB'ye gidilirse trigger engeller ve aynı anlamlı mesaja çevrilir.
        ApiException mapped = dbError("UPDATE employees SET is_active = false WHERE employee_id = " + empId);
        assertThat(mapped.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(mapped.getMessage()).contains("Zimmetli cihazı olan çalışan");
    }

    @Test
    void lastActiveAdminsEmployeeRecordCannotBeDeactivated() throws Exception {
        // iots_manager_test'te örnek veri yok; bu testte tek aktif ADMIN setUp'takidir.
        String admin = token(ADMIN_EMAIL);
        as(admin, patch("/api/v1/employees/" + adminEmpId + "/status"),"{\"active\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("son aktif ADMIN")));
        refresh();
        assertThat(jdbc.queryForObject("SELECT is_active FROM employees WHERE employee_id = ?", Boolean.class, adminEmpId))
                .isTrue();
    }

    @Test
    void departmentWithActiveEmployeesCannotBeDeactivatedAndInactiveDepartmentTakesNoEmployees() throws Exception {
        String admin = token(ADMIN_EMAIL);
        as(admin, patch("/api/v1/departments/" + deptId + "/status"),"{\"active\":false}")
                .andExpect(status().isConflict());

        int empty = jdbc.queryForObject(
                "INSERT INTO departments (name) VALUES ('ED Boş Departman') RETURNING department_id", Integer.class);
        as(admin, patch("/api/v1/departments/" + empty + "/status"),"{\"active\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        as(admin, post("/api/v1/employees"),"{\"departmentId\":" + empty
                        + ",\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"ed.yeni@itops.local\",\"hireDate\":\"2024-01-15\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Pasif departmana çalışan eklenemez veya taşınamaz"));
        as(admin, get("/api/v1/departments?active=false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.departmentId == " + empty + ")]").exists())
                .andExpect(jsonPath("$[?(@.departmentId == " + deptId + ")]").doesNotExist());
    }

    // ------------------------------------------------------------------ satır bazlı görünürlük / roller

    @Test
    void employeeSeesOnlyOwnRecordAndDepartments() throws Exception {
        String emp = token(EMP_EMAIL);
        as(emp, get("/api/v1/employees/" + empId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMP_EMAIL));
        as(emp, get("/api/v1/employees/" + otherEmpId)).andExpect(status().isForbidden());
        as(emp, get("/api/v1/employees")).andExpect(status().isForbidden());
        as(emp, get("/api/v1/departments")).andExpect(status().isOk());
        as(emp, put("/api/v1/employees/" + empId),"{\"departmentId\":" + deptId
                + ",\"firstName\":\"X\",\"lastName\":\"Y\",\"hireDate\":\"2024-01-15\"}").andExpect(status().isForbidden());
    }

    @Test
    void itStaffReadsAllEmployeesWithFiltersButCannotWrite() throws Exception {
        String it = token(IT_EMAIL);
        as(it, get("/api/v1/employees?departmentId=" + deptId + "&active=true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)));
        as(it, get("/api/v1/employees/" + otherEmpId)).andExpect(status().isOk());
        as(it, patch("/api/v1/employees/" + otherEmpId + "/status"),"{\"active\":false}")
                .andExpect(status().isForbidden());
        refresh();
        assertThat(jdbc.queryForObject("SELECT is_active FROM employees WHERE employee_id = ?", Boolean.class, otherEmpId))
                .isTrue();
    }

    // ------------------------------------------------------------------ PUT /users/{id} aynı mantığı kullanır

    @Test
    void userUpdateAndEmployeeUpdateShareSameProfileLogic() throws Exception {
        String admin = token(ADMIN_EMAIL);
        as(admin, put("/api/v1/users/" + empUserId),
                        "{\"firstName\":\"  Ayşe \",\"lastName\":\"Işık\",\"phone\":\" \",\"jobTitle\":\"Analist\"}")
                .andExpect(status().isOk());
        as(admin, get("/api/v1/employees/" + empId))
                .andExpect(jsonPath("$.firstName").value("Ayşe"))   // aynı kırpma kuralı
                .andExpect(jsonPath("$.phone").doesNotExist())       // boş -> NULL
                .andExpect(jsonPath("$.email").value(EMP_EMAIL));
    }

    // ------------------------------------------------------------------ DB son savunma hattı -> anlamlı hata

    @Test
    void realDatabaseViolationsAreMappedToMeaningfulMessages() {
        ApiException e = dbError("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (" + deptId + ", 'A', 'B', 'ED.Buyuk@itops.local', CURRENT_DATE)");
        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(e.getMessage()).isEqualTo("E-posta küçük harfle kaydedilmelidir");

        e = dbError("INSERT INTO employees (department_id, first_name, last_name, email, hire_date) "
                + "VALUES (" + deptId + ", 'A', 'B', '" + EMP_EMAIL + "', CURRENT_DATE)");
        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.getMessage()).isEqualTo("Bu e-posta adresi başka bir çalışana kayıtlı");

        e = dbError("INSERT INTO departments (name) VALUES ('ED Test Departmanı')");
        assertThat(e.getMessage()).isEqualTo("Bu isimde bir departman zaten var");

        e = dbError("DELETE FROM employees WHERE employee_id = " + otherEmpId);
        assertThat(e.getMessage()).contains("silinemez");
    }

    /**
     * SQL'i bir SAVEPOINT içinde çalıştırır; hata olursa savepoint'e geri döner (test transaction'i
     * bozulmaz) ve hatayı uygulamanın kullandığı DatabaseErrorMapper'dan geçirir.
     */
    private ApiException dbError(String sql) {
        refresh();
        DataAccessException error = jdbc.execute((ConnectionCallback<DataAccessException>) con -> {
            Savepoint sp = con.setSavepoint();
            try {
                jdbc.update(sql);
                return null;
            } catch (DataAccessException ex) {
                con.rollback(sp);
                return ex;
            }
        });
        assertThat(error).as("SQL hata vermeliydi: " + sql).isInstanceOf(DataIntegrityViolationException.class);
        return DatabaseErrorMapper.map(error);
    }
}
