package com.itops.manager.integration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Faz 2: zimmet / iade / devir / teslim onayı (gerçek trigger ve fn_* fonksiyonları).
 * Not: PostgreSQL'de bir trigger hatası transaction'i iptal eder; bu yüzden DB kaynaklı hata beklentisi
 * her testin SON adımıdır (test transaction'i tek olduğu için).
 */
class AssignmentIntegrationTest extends IntegrationTestBase {

    private String assignBody(int asset, int emp) {
        return "{\"assetId\":" + asset + ",\"employeeId\":" + emp + ",\"deliveryCondition\":\"NEW\",\"notes\":\"Teslim\"}";
    }

    private int assign(int asset, int emp) throws Exception {
        return read(as(it, post("/api/v1/assignments"), assignBody(asset, emp)).andExpect(status().isCreated()))
                .get("assignmentId").asInt();
    }

    private String assetStatus(int asset) {
        return jdbc.queryForObject("SELECT status FROM assets WHERE asset_id = ?", String.class, asset);
    }

    @Test
    void assignSetsAssignedNotifiesAndBlocksDoubleAssignment() throws Exception {
        int asset = newAsset("ZM-1");
        int id = assign(asset, empA);
        assertThat(assetStatus(asset)).isEqualTo("ASSIGNED");
        assertThat(auditCount("assignments", "ASSIGN")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications n JOIN users u ON u.user_id = n.recipient_id "
                + "WHERE u.employee_id = ? AND n.notification_type = 'ASSET_ASSIGNED'", Long.class, empA)).isEqualTo(1);
        as(it, get("/api/v1/assignments?active=true&q=ZM-1")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].assignmentId").value(id))
                .andExpect(jsonPath("$.content[0].assignedByName").value("Elif Teknik"));
        // çalışan artık cihazı görebilir
        as(userA, get("/api/v1/assets/" + asset)).andExpect(status().isOk());
        as(userB, get("/api/v1/assets/" + asset)).andExpect(status().isForbidden());
        // çift zimmet engeli (trigger: yalnızca AVAILABLE zimmetlenebilir) -> son adım
        as(it, post("/api/v1/assignments"), assignBody(asset, empB)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("AVAILABLE")));
    }

    @Test
    void returnMakesAssetAvailableEvenWhenDamaged() throws Exception {
        int asset = newAsset("ZM-2");
        int id = assign(asset, empA);
        as(it, post("/api/v1/assignments/" + id + "/return"),
                "{\"returnCondition\":\"DAMAGED\",\"damageDescription\":\"Ekran çatlak\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returnType").value("RETURN"))
                .andExpect(jsonPath("$.returnedByName").value("Elif Teknik"));
        assertThat(assetStatus(asset)).isEqualTo("AVAILABLE");   // hasarlı iade de AVAILABLE
        assertThat(jdbc.queryForObject("SELECT physical_condition FROM assets WHERE asset_id = ?", String.class, asset))
                .isEqualTo("DAMAGED");
        assertThat(auditCount("assignments", "RETURN")).isEqualTo(1);
        // iade edilmiş zimmet tekrar iade edilemez (fn_return_asset: Aktif zimmet bulunamadı) -> son adım
        as(it, post("/api/v1/assignments/" + id + "/return"), "{\"returnCondition\":\"GOOD\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void returnWithMarkFaultyMakesFaultyWithSeparateAudit() throws Exception {
        int asset = newAsset("ZM-3");
        int id = assign(asset, empA);
        as(admin, post("/api/v1/assignments/" + id + "/return"),
                "{\"returnCondition\":\"POOR\",\"markFaulty\":true}").andExpect(status().isOk());
        assertThat(assetStatus(asset)).isEqualTo("FAULTY");
        assertThat(auditCount("assets", "STATUS_CHANGE")).isEqualTo(1);
    }

    @Test
    void damagedReturnRequiresDescription() throws Exception {
        int id = assign(newAsset("ZM-4"), empA);
        as(it, post("/api/v1/assignments/" + id + "/return"), "{\"returnCondition\":\"DAMAGED\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("hasar")));
    }

    @Test
    void transferClosesOldAndOpensNewInOneTransaction() throws Exception {
        int asset = newAsset("ZM-5");
        int id = assign(asset, empA);
        int newId = read(as(it, post("/api/v1/assignments/" + id + "/transfer"), "{\"newEmployeeId\":" + empB + "}")
                .andExpect(status().isCreated())).get("assignmentId").asInt();
        assertThat(newId).isNotEqualTo(id);
        assertThat(assetStatus(asset)).isEqualTo("ASSIGNED");
        as(it, get("/api/v1/assets/" + asset + "/assignments")).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].employeeId").value(empB))
                .andExpect(jsonPath("$[0].returnedAt").value(nullValue()))
                .andExpect(jsonPath("$[1].returnType").value("TRANSFER"));
        as(it, post("/api/v1/assignments/" + newId + "/transfer"), "{\"newEmployeeId\":" + empB + "}")
                .andExpect(status().isBadRequest());
        as(it, post("/api/v1/assignments/" + id + "/transfer"), "{\"newEmployeeId\":" + empA + "}")
                .andExpect(status().isConflict());   // eski kayıt zaten kapandı
    }

    @Test
    void employeeAcknowledgesOnlyOwnAndSeesOnlyOwn() throws Exception {
        int asset = newAsset("ZM-6");
        int id = assign(asset, empA);
        assign(newAsset("ZM-7"), empB);

        as(userB, post("/api/v1/assignments/" + id + "/acknowledge")).andExpect(status().isForbidden());
        as(it, post("/api/v1/assignments/" + id + "/acknowledge")).andExpect(status().isForbidden());
        as(userA, post("/api/v1/assignments/" + id + "/acknowledge")).andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledgedAt").isNotEmpty());
        as(userA, post("/api/v1/assignments/" + id + "/acknowledge")).andExpect(status().isOk());   // idempotent

        as(userA, get("/api/v1/assignments/my")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].assetTag").value("ZM-6"));
        as(userA, get("/api/v1/assignments")).andExpect(status().isForbidden());
        as(userA, get("/api/v1/employees/" + empB + "/assignments")).andExpect(status().isForbidden());
        as(userA, get("/api/v1/employees/" + empA + "/assignments")).andExpect(status().isOk());
        as(userB, get("/api/v1/assignments/" + id)).andExpect(status().isForbidden());
        as(userA, post("/api/v1/assignments"), assignBody(asset, empA)).andExpect(status().isForbidden());
        as(userA, post("/api/v1/assignments/" + id + "/return"), "{\"returnCondition\":\"GOOD\"}")
                .andExpect(status().isForbidden());
    }

    @Test
    void inactiveEmployeeCannotReceiveAsset() throws Exception {
        int asset = newAsset("ZM-8");
        int passive = employee("zm.pasif@itops.local", "Pasif", "Kisi");
        jdbc.update("UPDATE employees SET is_active = false WHERE employee_id = ?", passive);
        as(it, post("/api/v1/assignments"), assignBody(asset, passive)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Pasif")));
    }

    @Test
    void sharedAssetCannotBeAssigned() throws Exception {
        int asset = read(as(admin, post("/api/v1/assets"), "{\"assetTag\":\"ZM-9\",\"categoryId\":" + categoryId
                + ",\"departmentId\":" + deptId + ",\"brand\":\"HP\",\"model\":\"Ortak\"}")
                .andExpect(status().isCreated())).get("assetId").asInt();
        as(it, post("/api/v1/assignments"), assignBody(asset, empA)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Ortak")));
    }

    @Test
    void unknownAssetOrEmployeeIs404() throws Exception {
        as(it, post("/api/v1/assignments"), assignBody(999999, empA)).andExpect(status().isNotFound());
        as(it, post("/api/v1/assignments"), assignBody(newAsset("ZM-10"), 999999)).andExpect(status().isNotFound());
        as(it, post("/api/v1/assignments/999999/return"), "{\"returnCondition\":\"GOOD\"}").andExpect(status().isNotFound());
    }
}
