package com.itops.manager.integration;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Faz 6: bildirim merkezi, zamanlı üretim fonksiyonu, denetim kayıtları ve yeni audit yazımları. */
class NotificationAuditIntegrationTest extends IntegrationTestBase {

    @Test
    void notificationsArePersonalAndCanBeMarkedRead() throws Exception {
        int asset = newAsset("NT-1");
        as(it, post("/api/v1/assignments"), "{\"assetId\":" + asset + ",\"employeeId\":" + empA + "}").andExpect(status().isCreated());
        as(userA, get("/api/v1/notifications/unread-count")).andExpect(jsonPath("$.unread").value(1));
        long id = read(as(userA, get("/api/v1/notifications?unread=true")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].notificationType").value("ASSET_ASSIGNED"))).get("content").get(0).get("notificationId").asLong();
        // başka kullanıcı okunmuş yapamaz (varlığı da gizli: 404)
        as(userB, patch("/api/v1/notifications/" + id + "/read")).andExpect(status().isNotFound());
        as(userB, get("/api/v1/notifications")).andExpect(jsonPath("$.totalElements").value(0));
        as(userA, patch("/api/v1/notifications/" + id + "/read")).andExpect(status().isOk()).andExpect(jsonPath("$.unread").value(0));
        as(userA, post("/api/v1/notifications/read-all")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT is_read FROM notifications WHERE notification_id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void generateDueIsAdminOnlyAndIdempotent() throws Exception {
        as(admin, post("/api/v1/assets"), "{\"assetTag\":\"NT-2\",\"categoryId\":" + categoryId + ",\"brand\":\"A\",\"model\":\"B\","
                + "\"warrantyStartDate\":\"2024-01-01\",\"warrantyEndDate\":\"" + java.time.LocalDate.now().plusDays(20) + "\"}")
                .andExpect(status().isCreated());
        as(it, post("/api/v1/notifications/generate")).andExpect(status().isForbidden());
        as(userA, post("/api/v1/notifications/generate")).andExpect(status().isForbidden());
        int first = read(as(admin, post("/api/v1/notifications/generate")).andExpect(status().isOk())).get("created").asInt();
        assertThat(first).isGreaterThanOrEqualTo(3);   // 1 ADMIN + 2 IT_STAFF için garanti uyarısı (diğer veriler de olabilir)
        as(admin, post("/api/v1/notifications/generate")).andExpect(jsonPath("$.created").value(0));   // idempotent
        as(it, get("/api/v1/notifications?type=WARRANTY_EXPIRING&severity=CRITICAL"))
                .andExpect(jsonPath("$.content[0].assetTag").value("NT-2"));
    }

    @Test
    void auditLogsAdminOnlyWithFiltersAndLoginRoleStatusAudits() throws Exception {
        // başarısız giriş (yanlış parola) -> LOGIN_FAILED
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "notifi.b@itops.local", "password", "yanlis-parola-1"))))
                .andExpect(status().isUnauthorized());
        int userBId = jdbc.queryForObject("SELECT user_id FROM users WHERE employee_id = ?", Integer.class, empB);
        as(admin, patch("/api/v1/users/" + userBId + "/role"), "{\"role\":\"IT_STAFF\"}").andExpect(status().isOk());
        as(admin, patch("/api/v1/users/" + userBId + "/status"), "{\"status\":\"DISABLED\"}").andExpect(status().isOk());

        as(admin, get("/api/v1/audit-logs?action=ROLE_CHANGE&entityType=users&entityId=" + userBId))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].oldValues.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.content[0].newValues.role").value("IT_STAFF"))
                .andExpect(jsonPath("$.content[0].actorName").value("Ali Yonetici"));
        as(admin, get("/api/v1/audit-logs?action=STATUS_CHANGE&entityId=" + userBId)).andExpect(jsonPath("$.totalElements").value(1));
        as(admin, get("/api/v1/audit-logs?action=LOGIN_FAILED&entityId=" + userBId))
                .andExpect(jsonPath("$.content[0].newValues.reason").value("BAD_PASSWORD"));
        as(admin, get("/api/v1/audit-logs?action=LOGIN_SUCCESS")).andExpect(status().isOk());
        as(it, get("/api/v1/audit-logs")).andExpect(status().isForbidden());
        as(userA, get("/api/v1/audit-logs")).andExpect(status().isForbidden());
    }
}
