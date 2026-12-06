package com.itops.manager.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Faz 4 analiz uçları: risk skoru, departman maliyeti, yaşam döngüsü, teslim tutanağı alanları.
 * Puanlar bilinen bir senaryoyla doğrulanır (her kural ayrı ayrı).
 */
class InsightIntegrationTest extends IntegrationTestBase {

    /** Yeni cihaz (yaş 0, garanti yok) + 3 arıza + gecikmiş bakım + alış fiyatının yarısını aşan bakım maliyeti. */
    private int riskyAsset() throws Exception {
        int id = newAsset("INS-RISK");   // alış fiyatı 1200, garanti bilgisi yok
        for (int i = 1; i <= 3; i++) {
            jdbc.update("INSERT INTO fault_records (asset_id, reported_by_id, description, reported_at) "
                    + "VALUES (?, ?, ?, now() - make_interval(days => ?))", id, itEmp, "Arıza " + i, i * 20);
        }
        jdbc.update("INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, updated_by_id) "
                + "VALUES (?, 'PREVENTIVE', 'PLANNED', CURRENT_DATE - 10, ?)", id, itEmp);
        jdbc.update("INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, completed_date, "
                + "cost, updated_by_id) VALUES (?, 'CORRECTIVE', 'COMPLETED', CURRENT_DATE - 40, CURRENT_DATE - 39, 700, ?)", id, itEmp);
        return id;
    }

    @Test
    void riskScoreExplainsEachRule() throws Exception {
        int id = riskyAsset();
        as(it, get("/api/v1/reports/asset-risk?assetId=" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].assetTag").value("INS-RISK"))
                .andExpect(jsonPath("$.items[0].agePoints").value(0))          // yeni cihaz
                .andExpect(jsonPath("$.items[0].faultPoints").value(30))       // 3 arıza x 10
                .andExpect(jsonPath("$.items[0].warrantyPoints").value(10))    // garanti bilgisi yok
                .andExpect(jsonPath("$.items[0].maintenancePoints").value(10)) // tarihi geçmiş planlı bakım
                .andExpect(jsonPath("$.items[0].costPoints").value(15))        // 700 >= 1200 * 0.5
                .andExpect(jsonPath("$.items[0].riskScore").value(65))
                .andExpect(jsonPath("$.items[0].riskLevel").value("HIGH"))
                .andExpect(jsonPath("$.thresholds.high").value(60));
        as(it, get("/api/v1/reports/asset-risk?level=HIGH")).andExpect(status().isOk());
        as(it, get("/api/v1/reports/asset-risk?level=COK")).andExpect(status().isBadRequest());
        as(userA, get("/api/v1/reports/asset-risk")).andExpect(status().isForbidden());
    }

    @Test
    void departmentCostsOnlyAdminAndGroupedByHolderDepartment() throws Exception {
        int id = riskyAsset();
        as(it, post("/api/v1/assignments"), "{\"assetId\":" + id + ",\"employeeId\":" + empA + "}").andExpect(status().isCreated());

        JsonNode rows = read(as(admin, get("/api/v1/reports/department-costs")).andExpect(status().isOk()));
        String deptName = jdbc.queryForObject("SELECT name FROM departments WHERE department_id = ?", String.class, deptId);
        JsonNode mine = null;
        for (JsonNode r : rows) {
            if (deptName.equals(r.get("department").asText())) {
                mine = r;
            }
        }
        assertThat(mine).as("zimmetli çalışanın departmanı listede olmalı").isNotNull();
        assertThat(mine.get("assetCount").asInt()).isEqualTo(1);
        assertThat(mine.get("maintenanceCost").decimalValue()).isEqualByComparingTo("700");

        as(it, get("/api/v1/reports/department-costs")).andExpect(status().isForbidden());     // kurumsal maliyet: yalnızca ADMIN
        as(userA, get("/api/v1/reports/department-costs")).andExpect(status().isForbidden());
    }

    @Test
    void timelineCombinesEventsAndIsStaffOnly() throws Exception {
        int id = riskyAsset();
        int asg = read(as(it, post("/api/v1/assignments"), "{\"assetId\":" + id + ",\"employeeId\":" + empA + "}")
                .andExpect(status().isCreated())).get("assignmentId").asInt();

        JsonNode events = read(as(it, get("/api/v1/assets/" + id + "/timeline")).andExpect(status().isOk()));
        java.util.Set<String> types = new java.util.HashSet<>();
        events.forEach(e -> types.add(e.get("eventType").asText()));
        assertThat(types).contains("CREATED", "ASSIGNED", "FAULT", "MAINTENANCE");

        // Çalışan, cihaz kendisine zimmetli olsa bile yaşam döngüsünü (tüm geçmiş) göremez
        as(userA, get("/api/v1/assets/" + id + "/timeline")).andExpect(status().isForbidden());
        as(it, get("/api/v1/assets/999999/timeline")).andExpect(status().isNotFound());

        // Teslim tutanağı için zimmet kaydı seri no / unvan alanlarını taşır; çalışan kendi kaydını görür
        as(userA, get("/api/v1/assignments/" + asg)).andExpect(status().isOk())
                .andExpect(jsonPath("$.assetTag").value("INS-RISK"))
                .andExpect(jsonPath("$.serialNumber").hasJsonPath());
        as(userB, get("/api/v1/assignments/" + asg)).andExpect(status().isForbidden());
    }
}
