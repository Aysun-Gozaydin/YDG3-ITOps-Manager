package com.itops.manager.repository.query;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Salt-okunur rapor sorguları. Agirlikla 03_views.sql view'larini kullanır; her rapor satırı
 * sütun adları camelCase'e çevrilmiş bir Map'tir (rapor DTO'su; entity değildir).
 * Interval tipleri doğrudan döndürülmez, saat/dakika sayısına çevrilir.
 */
@Repository
public class ReportQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ReportQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ özet

    public Map<String, Object> summary() {
        return one("""
                SELECT (SELECT count(*) FROM assets WHERE status <> 'RETIRED') AS total_assets,
                       (SELECT count(*) FROM assets WHERE status = 'AVAILABLE') AS available_assets,
                       (SELECT count(*) FROM assets WHERE status = 'ASSIGNED') AS assigned_assets,
                       (SELECT count(*) FROM assets WHERE status = 'IN_MAINTENANCE') AS maintenance_assets,
                       (SELECT count(*) FROM assets WHERE status = 'FAULTY') AS faulty_assets,
                       (SELECT count(*) FROM assets WHERE status = 'RETIRED') AS retired_assets,
                       (SELECT count(*) FROM v_active_assignments) AS active_assignments,
                       (SELECT count(*) FROM v_active_assignments WHERE acknowledged_at IS NULL) AS pending_acknowledgements,
                       (SELECT count(*) FROM v_open_tickets) AS open_tickets,
                       (SELECT count(*) FROM v_open_tickets WHERE priority IN ('HIGH','CRITICAL')) AS urgent_open_tickets,
                       (SELECT count(*) FROM v_open_tickets WHERE assignee_name IS NULL) AS unassigned_tickets,
                       (SELECT count(*) FROM v_warranty_status WHERE warranty_state = 'EXPIRING_SOON') AS warranty_expiring,
                       (SELECT count(*) FROM v_warranty_status WHERE warranty_state = 'EXPIRED') AS warranty_expired,
                       (SELECT count(*) FROM v_maintenance_schedule WHERE is_overdue) AS overdue_maintenance,
                       (SELECT count(*) FROM v_maintenance_schedule WHERE status = 'PLANNED'
                            AND days_until BETWEEN 0 AND 30) AS upcoming_maintenance,
                       (SELECT count(*) FROM fault_records WHERE status IN ('OPEN','INVESTIGATING')) AS open_faults,
                       (SELECT count(*) FROM v_repeated_faults) AS repeated_fault_assets
                """, Map.of());
    }

    public List<Map<String, Object>> assetStatusCounts() {
        return list("SELECT status, count(*) AS count FROM assets GROUP BY status ORDER BY count DESC", Map.of());
    }

    public List<Map<String, Object>> categoryCounts() {
        return list("""
                SELECT c.name AS category, count(a.asset_id) FILTER (WHERE a.status <> 'RETIRED') AS count
                  FROM asset_categories c LEFT JOIN assets a ON a.category_id = c.category_id
                 GROUP BY c.name ORDER BY count DESC, c.name
                """, Map.of());
    }

    /** v_department_asset_distribution (CTE + GROUP BY). */
    public List<Map<String, Object>> departmentDistribution() {
        return list("SELECT * FROM v_department_asset_distribution ORDER BY department_name, usage_type", Map.of());
    }

    /** v_warranty_status; state NULL = EXPIRING_SOON + EXPIRED (aksiyon gerekenler). */
    public List<Map<String, Object>> warranty(String state, int limit) {
        return list("""
                SELECT * FROM v_warranty_status
                 WHERE (CAST(:state AS varchar) IS NULL AND warranty_state IN ('EXPIRING_SOON','EXPIRED'))
                    OR warranty_state = :state
                 -- Önce yaklaşanlar (en yakın bitiş önce), sonra bitenler (en yeni biten önce):
                 -- iki grupta da bugüne en yakın tarih en üstte.
                 ORDER BY (warranty_state <> 'EXPIRING_SOON'), abs(warranty_end_date - CURRENT_DATE) NULLS LAST
                 LIMIT :limit
                """, new MapSqlParameterSource("state", state).addValue("limit", limit));
    }

    /** v_open_tickets (öncelik sıralı). age interval yerine saat. */
    public List<Map<String, Object>> openTickets(int limit) {
        return list("""
                SELECT ticket_id, title, category, priority, status, requester_name, assignee_name, asset_tag, created_at,
                       (EXTRACT(EPOCH FROM age) / 3600)::bigint AS age_hours
                  FROM v_open_tickets LIMIT :limit
                """, Map.of("limit", limit));
    }

    public List<Map<String, Object>> workload() {
        return list("SELECT * FROM v_it_staff_workload ORDER BY active_tickets DESC, staff_name", Map.of());
    }

    public List<Map<String, Object>> repeatedFaults() {
        return list("SELECT * FROM v_repeated_faults ORDER BY fault_count DESC, last_fault_at DESC", Map.of());
    }

    public List<Map<String, Object>> maintenanceSchedule(int limit) {
        return list("SELECT * FROM v_maintenance_schedule ORDER BY scheduled_date LIMIT :limit", Map.of("limit", limit));
    }

    public List<Map<String, Object>> maintenanceDue() {
        return list("SELECT * FROM v_maintenance_due_by_interval ORDER BY days_overdue DESC", Map.of());
    }

    /** Talep istatistiği: kategori bazında sayı + ortalama çözüm süresi (fn_ticket_resolution_time). */
    public List<Map<String, Object>> ticketStatsByCategory() {
        return list("""
                SELECT category, count(*) AS total,
                       count(*) FILTER (WHERE status IN ('OPEN','IN_PROGRESS','WAITING')) AS open,
                       count(*) FILTER (WHERE status IN ('RESOLVED','CLOSED')) AS resolved,
                       round((avg(EXTRACT(EPOCH FROM fn_ticket_resolution_time(ticket_id))) / 3600)::numeric, 1)
                           AS avg_resolution_hours
                  FROM support_tickets GROUP BY category ORDER BY total DESC
                """, Map.of());
    }

    /** Son 6 ay: açılan / çözülen talep sayısı (generate_series + LEFT JOIN). */
    public List<Map<String, Object>> ticketTrend() {
        return list("""
                WITH months AS (
                    SELECT generate_series(date_trunc('month', now()) - interval '5 months',
                                           date_trunc('month', now()), interval '1 month') AS m)
                SELECT to_char(m, 'YYYY-MM') AS month,
                       (SELECT count(*) FROM support_tickets t WHERE date_trunc('month', t.created_at) = m) AS opened,
                       (SELECT count(*) FROM support_tickets t WHERE date_trunc('month', t.resolved_at) = m) AS resolved
                  FROM months ORDER BY m
                """, Map.of());
    }

    /** Maliyet: kategori bazında satın alma değeri + bakım/servis maliyeti (fn_asset_total_maintenance_cost). */
    public List<Map<String, Object>> costByCategory() {
        return list("""
                SELECT c.name AS category, count(a.asset_id) AS asset_count,
                       COALESCE(sum(a.purchase_price), 0) AS purchase_value,
                       COALESCE(sum(fn_asset_total_maintenance_cost(a.asset_id)), 0) AS maintenance_cost
                  FROM asset_categories c LEFT JOIN assets a ON a.category_id = c.category_id
                 GROUP BY c.name HAVING count(a.asset_id) > 0 ORDER BY purchase_value DESC
                """, Map.of());
    }

    /** En çok bakım/servis maliyeti olan cihazlar (alt sorgu + fonksiyon). */
    public List<Map<String, Object>> topMaintenanceCostAssets(int limit) {
        return list("""
                SELECT * FROM (
                    SELECT a.asset_id, a.asset_tag, a.brand, a.model, a.purchase_price,
                           fn_asset_total_maintenance_cost(a.asset_id) AS maintenance_cost
                      FROM assets a) x
                 WHERE maintenance_cost > 0 ORDER BY maintenance_cost DESC LIMIT :limit
                """, Map.of("limit", limit));
    }

    /** Departman bazında zimmetli cihaz değeri (aktif zimmet üzerinden). */
    public List<Map<String, Object>> departmentAssetValue() {
        return list("""
                SELECT d.name AS department, count(*) AS asset_count, COALESCE(sum(a.purchase_price), 0) AS asset_value
                  FROM assignments asg
                  JOIN assets a ON a.asset_id = asg.asset_id
                  JOIN employees e ON e.employee_id = asg.employee_id
                  JOIN departments d ON d.department_id = e.department_id
                 WHERE asg.returned_at IS NULL
                 GROUP BY d.name ORDER BY asset_value DESC
                """, Map.of());
    }

    /** Son işlemler (audit_logs + aktör adı). */
    public List<Map<String, Object>> recentActivity(int limit) {
        return list("""
                SELECT l.audit_id, l.action, l.entity_type, l.entity_id, l.created_at,
                       e.first_name || ' ' || e.last_name AS actor_name
                  FROM audit_logs l
                  LEFT JOIN users u ON u.user_id = l.actor_user_id
                  LEFT JOIN employees e ON e.employee_id = u.employee_id
                 ORDER BY l.created_at DESC, l.audit_id DESC LIMIT :limit
                """, Map.of("limit", limit));
    }

    /** Çalışanın kendi özeti (EMPLOYEE dashboard). */
    public Map<String, Object> mySummary(Integer employeeId, Integer userId) {
        return one("""
                SELECT (SELECT count(*) FROM assignments WHERE employee_id = :e AND returned_at IS NULL) AS my_assets,
                       (SELECT count(*) FROM assignments WHERE employee_id = :e AND returned_at IS NULL
                            AND acknowledged_at IS NULL) AS pending_acknowledgements,
                       (SELECT count(*) FROM support_tickets WHERE requester_id = :e
                            AND status IN ('OPEN','IN_PROGRESS','WAITING')) AS my_open_tickets,
                       (SELECT count(*) FROM support_tickets WHERE requester_id = :e) AS my_total_tickets,
                       (SELECT count(*) FROM support_tickets WHERE assigned_to_id = :e
                            AND status IN ('OPEN','IN_PROGRESS','WAITING')) AS assigned_open_tickets,
                       (SELECT count(*) FROM maintenance_records WHERE assigned_to_id = :e
                            AND status IN ('PLANNED','IN_PROGRESS','WAITING')) AS assigned_maintenance,
                       (SELECT count(*) FROM notifications WHERE recipient_id = :u AND NOT is_read) AS unread_notifications
                """, Map.of("e", employeeId, "u", userId));
    }

    // ------------------------------------------------------------------ yardımcılar

    private List<Map<String, Object>> list(String sql, Map<String, ?> params) {
        return jdbc.query(sql, params, MAPPER);
    }

    private List<Map<String, Object>> list(String sql, MapSqlParameterSource params) {
        return jdbc.query(sql, params, MAPPER);
    }

    private Map<String, Object> one(String sql, Map<String, ?> params) {
        return jdbc.query(sql, params, MAPPER).get(0);
    }

    /** Satırı sütun adları camelCase olan bir Map'e çevirir (InsightQueryRepository de kullanır). */
    static final RowMapper<Map<String, Object>> MAPPER = (rs, i) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        ResultSetMetaData md = rs.getMetaData();
        for (int c = 1; c <= md.getColumnCount(); c++) {
            Object v = rs.getObject(c);
            if (v instanceof Timestamp ts) {
                v = ts.toInstant().toString();
            } else if (v instanceof Date d) {
                v = d.toLocalDate().toString();
            }
            m.put(AssetSpecRepository.camel(md.getColumnLabel(c)), v);
        }
        return m;
    };
}
