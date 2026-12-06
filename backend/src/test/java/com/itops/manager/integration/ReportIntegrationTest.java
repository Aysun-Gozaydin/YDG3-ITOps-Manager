package com.itops.manager.integration;

import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Faz 4: rapor endpoint'leri gerçek view/fonksiyonlarla çalışıyor mu ve rol yetkisi doğru mu. */
class ReportIntegrationTest extends IntegrationTestBase {

    @Test
    void staffReportsRunOnRealViews() throws Exception {
        int asset = newAsset("RP-1");
        as(it, post("/api/v1/assignments"), "{\"assetId\":" + asset + ",\"employeeId\":" + empA + "}").andExpect(status().isCreated());
        as(userA, post("/api/v1/tickets"), "{\"title\":\"Rapor talebi\",\"category\":\"NETWORK\"}").andExpect(status().isCreated());

        as(it, get("/api/v1/reports/overview")).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalAssets").isNumber())
                .andExpect(jsonPath("$.summary.activeAssignments").isNumber())
                .andExpect(jsonPath("$.departmentDistribution").isArray())
                .andExpect(jsonPath("$.ticketTrend.length()").value(6));
        as(it, get("/api/v1/reports/inventory")).andExpect(status().isOk());
        as(it, get("/api/v1/reports/tickets")).andExpect(status().isOk()).andExpect(jsonPath("$.byCategory").isArray());
        as(it, get("/api/v1/reports/maintenance")).andExpect(status().isOk()).andExpect(jsonPath("$.due").isArray());
        as(it, get("/api/v1/reports/warranty?state=NO_WARRANTY")).andExpect(status().isOk());
        as(admin, get("/api/v1/reports/costs")).andExpect(status().isOk()).andExpect(jsonPath("$.byCategory").isArray());
        as(admin, get("/api/v1/reports/recent-activity?limit=5")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").exists());
        as(userA, get("/api/v1/reports/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.myAssets").value(1))
                .andExpect(jsonPath("$.myOpenTickets").value(1))
                .andExpect(jsonPath("$.pendingAcknowledgements").value(1))
                .andExpect(jsonPath("$.unreadNotifications").value(1));
    }

    @Test
    void employeeCannotSeeCorporateReportsAndItCannotSeeCosts() throws Exception {
        for (String path : new String[]{"overview", "inventory", "tickets", "maintenance", "warranty", "costs", "recent-activity"}) {
            as(userA, get("/api/v1/reports/" + path)).andExpect(status().isForbidden());
        }
        as(it, get("/api/v1/reports/costs")).andExpect(status().isForbidden());
        as(it, get("/api/v1/reports/recent-activity")).andExpect(status().isForbidden());
    }
}
