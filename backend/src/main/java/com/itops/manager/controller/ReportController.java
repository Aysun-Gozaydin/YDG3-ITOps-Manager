package com.itops.manager.controller;

import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.InsightService;
import com.itops.manager.service.ReportService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * /api/v1/reports: /me tüm roller; /costs, /department-costs ve /recent-activity yalnızca ADMIN; diğerleri ADMIN + IT_STAFF.
 * EMPLOYEE kurumsal raporlara giremez (403, SecurityConfig).
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService service;
    private final InsightService insights;

    public ReportController(ReportService service, InsightService insights) {
        this.service = service;
        this.insights = insights;
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal AuthenticatedUser caller) {
        return service.me(caller);
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return service.overview();
    }

    @GetMapping("/inventory")
    public Map<String, Object> inventory() {
        return service.inventory();
    }

    @GetMapping("/tickets")
    public Map<String, Object> tickets() {
        return service.tickets();
    }

    @GetMapping("/maintenance")
    public Map<String, Object> maintenance() {
        return service.maintenance();
    }

    /** state: ACTIVE | EXPIRING_SOON | EXPIRED | NO_WARRANTY; boş = bitmek üzere + bitmiş. */
    @GetMapping("/warranty")
    public List<Map<String, Object>> warranty(@RequestParam(required = false) String state) {
        return service.warranty(state);
    }

    @GetMapping("/costs")
    public Map<String, Object> costs() {
        return service.costs();
    }

    @GetMapping("/recent-activity")
    public List<Map<String, Object>> recentActivity(@RequestParam(defaultValue = "10") int limit) {
        return service.recentActivity(limit);
    }

    /** Cihaz risk skoru ve yenileme önerisi (ADMIN + IT_STAFF). level: HIGH | MEDIUM | LOW; assetId: tek cihaz. */
    @GetMapping("/asset-risk")
    public Map<String, Object> assetRisk(@RequestParam(required = false) Integer assetId,
                                         @RequestParam(required = false) String level,
                                         @RequestParam(defaultValue = "200") int limit) {
        return insights.assetRisk(assetId, level, limit);
    }

    /** Departman bazlı bakım maliyeti (yalnızca ADMIN). */
    @GetMapping("/department-costs")
    public List<Map<String, Object>> departmentCosts() {
        return insights.departmentCosts();
    }
}
