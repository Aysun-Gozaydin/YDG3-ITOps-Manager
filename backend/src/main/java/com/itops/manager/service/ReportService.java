package com.itops.manager.service;

import com.itops.manager.repository.query.ReportQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dashboard ve raporlar (salt-okunur). Rol yetkisi SecurityConfig'te:
 *  - /reports/me: tüm roller (yalnızca kendi verisi).
 *  - teknik raporlar (envanter, garanti, talep, bakım, arıza, is yükü): ADMIN + IT_STAFF.
 *  - maliyet ve son işlemler (kurumsal maliyet / denetim): yalnızca ADMIN.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private final ReportQueryRepository q;
    private final ActorResolver actors;

    public ReportService(ReportQueryRepository q, ActorResolver actors) {
        this.q = q;
        this.actors = actors;
    }

    /** Staff dashboard'unun tek çağrıda ihtiyacı olan her şey. */
    public Map<String, Object> overview() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("summary", q.summary());
        m.put("assetStatus", q.assetStatusCounts());
        m.put("categories", q.categoryCounts());
        m.put("departmentDistribution", q.departmentDistribution());
        m.put("warranty", q.warranty(null, 8));
        m.put("openTickets", q.openTickets(8));
        m.put("maintenanceSchedule", q.maintenanceSchedule(8));
        m.put("repeatedFaults", q.repeatedFaults());
        m.put("workload", q.workload());
        m.put("ticketTrend", q.ticketTrend());
        return m;
    }

    public Map<String, Object> me(AuthenticatedUser caller) {
        return q.mySummary(actors.employeeId(caller), caller.userId());
    }

    public Map<String, Object> inventory() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("assetStatus", q.assetStatusCounts());
        m.put("categories", q.categoryCounts());
        m.put("departmentDistribution", q.departmentDistribution());
        m.put("warranty", q.warranty(null, 100));
        return m;
    }

    public Map<String, Object> tickets() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("byCategory", q.ticketStatsByCategory());
        m.put("trend", q.ticketTrend());
        m.put("workload", q.workload());
        m.put("open", q.openTickets(50));
        return m;
    }

    public Map<String, Object> maintenance() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schedule", q.maintenanceSchedule(100));
        m.put("due", q.maintenanceDue());
        m.put("repeatedFaults", q.repeatedFaults());
        return m;
    }

    public Map<String, Object> costs() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("byCategory", q.costByCategory());
        m.put("topMaintenanceCost", q.topMaintenanceCostAssets(10));
        m.put("departmentAssetValue", q.departmentAssetValue());
        return m;
    }

    public List<Map<String, Object>> recentActivity(int limit) {
        return q.recentActivity(Math.min(Math.max(limit, 1), 50));
    }

    public List<Map<String, Object>> warranty(String state) {
        return q.warranty(state, 500);
    }
}
