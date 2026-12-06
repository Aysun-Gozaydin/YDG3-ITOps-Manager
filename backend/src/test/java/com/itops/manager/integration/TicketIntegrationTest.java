package com.itops.manager.integration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Faz 3: destek talepleri (gerçek trigger: geçişler, durum geçmişi, IT_STAFF kontrolü, bildirim).
 * DB kaynaklı hata beklentisi her testin son adımıdır (test transaction'i tek).
 */
class TicketIntegrationTest extends IntegrationTestBase {

    private int open(String token, String title) throws Exception {
        return read(as(token, post("/api/v1/tickets"), "{\"title\":\"" + title + "\",\"description\":\"Açıklama\","
                + "\"category\":\"HARDWARE\"}").andExpect(status().isCreated())).get("ticket").get("ticketId").asInt();
    }

    private String st(int id, String s, String note) throws Exception {
        return "{\"status\":\"" + s + "\"" + (note == null ? "" : ",\"note\":\"" + note + "\"") + "}";
    }

    @Test
    void fullLifecycleWritesHistoryAndResolutionTime() throws Exception {
        int id = open(userA, "Laptop açılmıyor");
        as(it, patch("/api/v1/tickets/" + id), "{\"priority\":\"HIGH\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.priority").value("HIGH"));
        // IT_STAFF işleme alınca kendisine atanır
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "IN_PROGRESS", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.assignedToId").value(itEmp));
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "WAITING", null)).andExpect(status().isOk());
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "IN_PROGRESS", null)).andExpect(status().isOk());
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "RESOLVED", "Batarya değişti")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.resolutionMinutes").isNumber());
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "CLOSED", "Kullanıcı onayladı")).andExpect(status().isOk())
                .andExpect(jsonPath("$.resolutionNote", containsString("Kapanış notu: Kullanıcı onayladı")))
                .andExpect(jsonPath("$.history", hasSize(6)))   // NULL->OPEN + 5 geçiş (trigger yazdı)
                .andExpect(jsonPath("$.history[5].newStatus").value("CLOSED"));
        assertThat(auditCount("support_tickets", "STATUS_CHANGE")).isEqualTo(5);
        // talep sahibine durum bildirimi gitti (trigger). 5 geçiş var ama testte tek transaction olduğu için
        // now() sabit: iki IN_PROGRESS geçişi aynı dedup_key'i üretir ve ON CONFLICT ile tekillenir -> 4.
        // (Gerçek kullanımda her istek ayrı transaction'dir; anahtarlar farklı olur.)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications n JOIN users u ON u.user_id = n.recipient_id "
                + "WHERE u.employee_id = ? AND n.notification_type = 'TICKET_STATUS_CHANGED'", Long.class, empA)).isEqualTo(4);
        // kapalı talebe yorum yok (Service)
        as(userA, post("/api/v1/tickets/" + id + "/comments"), "{\"body\":\"tekrar\"}").andExpect(status().isConflict());
        // yeniden açma yok (trigger) -> son adım
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "IN_PROGRESS", null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("yeniden açılmaz")));
    }

    @Test
    void closingRequiresNote() throws Exception {
        int id = open(userA, "Yazıcı");
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "CLOSED", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Kapanış açıklaması")));
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "CLOSED", " ")).andExpect(status().isBadRequest());
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "CLOSED", "Mükerrer talep")).andExpect(status().isOk());
    }

    @Test
    void invalidTransitionRejectedByDb() throws Exception {
        int id = open(userA, "Ağ");
        as(it, patch("/api/v1/tickets/" + id + "/status"), st(id, "RESOLVED", "x")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("geçişine izin")));
    }

    @Test
    void onlyItStaffCanBeAssignedAdminCannot() throws Exception {
        int id = open(userA, "Atama");
        as(admin, patch("/api/v1/tickets/" + id + "/assign"), "{\"assigneeId\":" + it2Emp + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.assigneeName").value("Mert Teknik"));
        as(admin, get("/api/v1/tickets/workload")).andExpect(status().isOk());
        as(admin, patch("/api/v1/tickets/" + id + "/assign"), "{\"assigneeId\":" + adminEmp + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("IT_STAFF")));
    }

    @Test
    void employeeVisibilityPriorityAndAssetRules() throws Exception {
        int a = open(userA, "A talebi");
        open(userB, "B talebi");
        as(userA, get("/api/v1/tickets")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].ticketId").value(a));
        // requesterId parametresiyle başkasının talepleri listelenemez (zorla kendisi)
        as(userA, get("/api/v1/tickets?requesterId=" + empB)).andExpect(jsonPath("$.totalElements").value(1));
        as(userB, get("/api/v1/tickets/" + a)).andExpect(status().isForbidden());
        as(userB, post("/api/v1/tickets/" + a + "/comments"), "{\"body\":\"merhaba\"}").andExpect(status().isForbidden());
        as(userA, post("/api/v1/tickets/" + a + "/comments"), "{\"body\":\"Acil lütfen\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments", hasSize(1)));
        as(it, post("/api/v1/tickets/" + a + "/comments"), "{\"body\":\"Bakıyorum\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments[1].authorRole").value("IT_STAFF"));
        // çalışan öncelik belirleyemez, durum/atama yapamaz
        as(userA, post("/api/v1/tickets"), "{\"title\":\"X\",\"priority\":\"CRITICAL\"}").andExpect(status().isForbidden());
        as(userA, patch("/api/v1/tickets/" + a + "/status"), st(a, "CLOSED", "x")).andExpect(status().isForbidden());
        as(userA, patch("/api/v1/tickets/" + a), "{\"priority\":\"LOW\"}").andExpect(status().isForbidden());
        as(userA, get("/api/v1/tickets/workload")).andExpect(status().isForbidden());
        // çalışan yalnızca kendine zimmetli cihazı bağlar
        int asset = newAsset("TK-1");
        as(userA, post("/api/v1/tickets"), "{\"title\":\"Cihaz\",\"assetId\":" + asset + "}").andExpect(status().isForbidden());
        as(it, post("/api/v1/assignments"), "{\"assetId\":" + asset + ",\"employeeId\":" + empA + "}").andExpect(status().isCreated());
        as(userA, post("/api/v1/tickets"), "{\"title\":\"Cihaz\",\"assetId\":" + asset + "}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket.assetTag").value("TK-1"));
    }

    @Test
    void staffFiltersAndPaging() throws Exception {
        int x = open(userA, "Filtre-1");
        open(userB, "Filtre-2");
        as(it, patch("/api/v1/tickets/" + x + "/status"), st(x, "IN_PROGRESS", null)).andExpect(status().isOk());
        as(it, get("/api/v1/tickets?mine=true&q=Filtre")).andExpect(jsonPath("$.totalElements").value(1));
        as(it, get("/api/v1/tickets?unassigned=true&q=Filtre")).andExpect(jsonPath("$.totalElements").value(1));
        as(it, get("/api/v1/tickets?status=IN_PROGRESS&q=Filtre")).andExpect(jsonPath("$.content[0].ticketId").value(x));
        as(it, get("/api/v1/tickets").param("q", "#" + x)).andExpect(jsonPath("$.content[0].ticketId").value(x));
    }
}
