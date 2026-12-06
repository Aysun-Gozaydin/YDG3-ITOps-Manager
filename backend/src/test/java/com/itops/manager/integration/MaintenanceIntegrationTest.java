package com.itops.manager.integration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Faz 5: bakım / arıza / garanti servis (gerçek trigger'lar). DB hatası beklentisi son adımdır. */
class MaintenanceIntegrationTest extends IntegrationTestBase {

    private String assetStatus(int asset) {
        return jdbc.queryForObject("SELECT status FROM assets WHERE asset_id = ?", String.class, asset);
    }

    private int plan(int asset) throws Exception {
        return read(as(it, post("/api/v1/maintenance"), "{\"assetId\":" + asset + ",\"maintenanceType\":\"CORRECTIVE\","
                + "\"scheduledDate\":\"2026-11-20\",\"assignedToId\":" + itEmp + ",\"description\":\"Fan temizliği\"}")
                .andExpect(status().isCreated())).get("maintenance").get("maintenanceId").asInt();
    }

    private String st(String s) {
        return "{\"status\":\"" + s + "\"}";
    }

    @Test
    void maintenanceLifecycleSyncsAssetStatusAndHistory() throws Exception {
        int asset = newAsset("BK-1");
        as(it, post("/api/v1/assignments"), "{\"assetId\":" + asset + ",\"employeeId\":" + empA + "}").andExpect(status().isCreated());
        int id = plan(asset);
        assertThat(assetStatus(asset)).isEqualTo("ASSIGNED");
        as(it, patch("/api/v1/maintenance/" + id + "/status"), st("IN_PROGRESS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance.startedDate").isNotEmpty());
        assertThat(assetStatus(asset)).isEqualTo("IN_MAINTENANCE");
        as(it, put("/api/v1/maintenance/" + id), "{\"scheduledDate\":\"2026-11-20\",\"assignedToId\":" + itEmp
                + ",\"cost\":750,\"coveredByWarranty\":false,\"partsReplaced\":\"Fan\"}").andExpect(status().isOk());
        as(it, patch("/api/v1/maintenance/" + id + "/status"), st("COMPLETED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance.completedDate").isNotEmpty())
                .andExpect(jsonPath("$.history", hasSize(3)));
        assertThat(assetStatus(asset)).isEqualTo("ASSIGNED");   // zimmet hâlâ aktif -> ASSIGNED'a döner
        as(it, get("/api/v1/assets/" + asset)).andExpect(jsonPath("$.totalMaintenanceCost").value(750.0));
        as(it, get("/api/v1/maintenance?assetId=" + asset)).andExpect(jsonPath("$.totalElements").value(1));
        // kapanmış bakım değiştirilemez (trigger) -> son adım
        as(it, patch("/api/v1/maintenance/" + id + "/status"), st("CANCELLED")).andExpect(status().isConflict());
    }

    @Test
    void invalidMaintenanceTransition() throws Exception {
        int id = plan(newAsset("BK-2"));
        as(it, patch("/api/v1/maintenance/" + id + "/status"), st("COMPLETED")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("geçişine izin")));
    }

    @Test
    void adminCannotBeMaintenanceAssignee() throws Exception {
        as(admin, post("/api/v1/maintenance"), "{\"assetId\":" + newAsset("BK-3") + ",\"maintenanceType\":\"PREVENTIVE\","
                + "\"scheduledDate\":\"2026-12-01\",\"assignedToId\":" + adminEmp + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("IT_STAFF")));
    }

    @Test
    void faultLifecycleRequiresResultAndIsFinal() throws Exception {
        int asset = newAsset("BK-4");
        int id = read(as(it, post("/api/v1/faults"), "{\"assetId\":" + asset + ",\"faultType\":\"HARDWARE\","
                + "\"severity\":\"HIGH\",\"description\":\"Ekran titriyor\"}").andExpect(status().isCreated())).get("faultId").asInt();
        as(it, put("/api/v1/faults/" + id), "{\"status\":\"INVESTIGATING\",\"cause\":\"Kablo\"}").andExpect(status().isOk());
        as(it, put("/api/v1/faults/" + id), "{\"status\":\"RESOLVED\"}").andExpect(status().isBadRequest());
        as(it, put("/api/v1/faults/" + id), "{\"status\":\"RESOLVED\",\"actionTaken\":\"Kablo değişti\",\"resolutionNote\":\"Düzeldi\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        as(it, put("/api/v1/faults/" + id), "{\"status\":\"OPEN\"}").andExpect(status().isConflict());
        assertThat(auditCount("fault_records", "STATUS_CHANGE")).isEqualTo(2);
        as(userA, get("/api/v1/faults")).andExpect(status().isForbidden());
    }

    @Test
    void faultLinkedTicketMustBeSameAsset() throws Exception {
        int asset = newAsset("BK-5");
        int ticket = read(as(it, post("/api/v1/tickets"), "{\"title\":\"Başka cihaz\",\"assetId\":" + newAsset("BK-6") + "}")
                .andExpect(status().isCreated())).get("ticket").get("ticketId").asInt();
        as(it, post("/api/v1/faults"), "{\"assetId\":" + asset + ",\"ticketId\":" + ticket + ",\"description\":\"x\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("aynı cihaza")));
    }

    @Test
    void warrantyServiceWithinWarrantyThenComplete() throws Exception {
        int asset = read(as(admin, post("/api/v1/assets"), "{\"assetTag\":\"BK-7\",\"categoryId\":" + categoryId
                + ",\"brand\":\"Dell\",\"model\":\"X\",\"warrantyStartDate\":\"2026-01-01\",\"warrantyEndDate\":\"2028-01-01\"}")
                .andExpect(status().isCreated())).get("assetId").asInt();
        int id = read(as(it, post("/api/v1/warranty-services"), "{\"assetId\":" + asset + ",\"sentDate\":\"2026-11-10\","
                + "\"issueDescription\":\"Anakart\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SENT"))).get("warrantyServiceId").asInt();
        as(it, patch("/api/v1/warranty-services/" + id + "/complete"), "{\"status\":\"COMPLETED\",\"returnedDate\":\"2026-11-14\","
                + "\"resultNote\":\"Anakart değişti\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        as(it, patch("/api/v1/warranty-services/" + id + "/complete"), "{\"status\":\"REJECTED\",\"returnedDate\":\"2026-11-15\"}")
                .andExpect(status().isConflict());
        // garanti dışı tarihte "garanti kapsamında" iddiası (trigger) -> son adım
        as(it, post("/api/v1/warranty-services"), "{\"assetId\":" + asset + ",\"sentDate\":\"2025-06-01\","
                + "\"issueDescription\":\"Eski\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("garanti süresi dışında")));
    }
}
