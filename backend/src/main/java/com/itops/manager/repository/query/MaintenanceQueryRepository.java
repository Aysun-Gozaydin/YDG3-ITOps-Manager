package com.itops.manager.repository.query;

import com.itops.manager.dto.MaintenanceDtos.FaultItem;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceItem;
import com.itops.manager.dto.MaintenanceDtos.StatusHistoryItem;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceItem;
import com.itops.manager.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bakım, arıza ve garanti servis okuma sorguları. */
@Repository
public class MaintenanceQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MaintenanceQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ bakım

    private static final String M_SELECT = """
            SELECT m.*, a.asset_tag, a.brand || ' ' || a.model AS asset_model,
                   e.first_name || ' ' || e.last_name AS assignee_name,
                   (m.status = 'PLANNED' AND m.scheduled_date < CURRENT_DATE) AS overdue
            """;
    private static final String M_FROM = """
              FROM maintenance_records m
              JOIN assets a ON a.asset_id = m.asset_id
              LEFT JOIN employees e ON e.employee_id = m.assigned_to_id
             WHERE (CAST(:status AS varchar) IS NULL OR m.status = :status)
               AND (CAST(:open AS boolean) IS NULL OR (m.status IN ('PLANNED','IN_PROGRESS','WAITING')) = :open)
               AND (CAST(:type AS varchar) IS NULL OR m.maintenance_type = :type)
               AND (CAST(:assetId AS integer) IS NULL OR m.asset_id = :assetId)
               AND (CAST(:assignee AS integer) IS NULL OR m.assigned_to_id = :assignee)
               AND (CAST(:from AS date) IS NULL OR m.scheduled_date >= :from)
               AND (CAST(:to AS date) IS NULL OR m.scheduled_date <= :to)
               AND (CAST(:q AS varchar) IS NULL OR a.asset_tag ILIKE :q OR m.description ILIKE :q
                    OR m.service_provider ILIKE :q)
            """;

    public record MaintenanceFilter(String status, Boolean open, String type, Integer assetId, Integer assigneeId,
                                    LocalDate from, LocalDate to, String q) {
    }

    public PageResponse<MaintenanceItem> maintenance(MaintenanceFilter f, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", f.status()).addValue("open", f.open())
                .addValue("type", f.type()).addValue("assetId", f.assetId()).addValue("assignee", f.assigneeId())
                .addValue("from", f.from()).addValue("to", f.to()).addValue("q", SqlPaging.like(f.q()));
        return SqlPaging.page(jdbc, M_SELECT + M_FROM, "SELECT count(*)" + M_FROM, p, pageable,
                Map.of("scheduledDate", "m.scheduled_date", "status", "m.status", "assetTag", "a.asset_tag",
                        "cost", "m.cost"), "m.scheduled_date DESC, m.maintenance_id DESC", MaintenanceQueryRepository::maintenance);
    }

    public Optional<MaintenanceItem> maintenance(Integer id) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", null).addValue("open", null).addValue("type", null)
                .addValue("assetId", null).addValue("assignee", null).addValue("from", null).addValue("to", null)
                .addValue("q", null).addValue("id", id);
        return jdbc.query(M_SELECT + M_FROM + " AND m.maintenance_id = :id", p, MaintenanceQueryRepository::maintenance)
                .stream().findFirst();
    }

    public List<StatusHistoryItem> maintenanceHistory(Integer id) {
        return jdbc.query("""
                SELECT h.history_id, h.old_status, h.new_status, e.first_name || ' ' || e.last_name AS name, h.changed_at
                  FROM maintenance_status_history h JOIN employees e ON e.employee_id = h.changed_by_id
                 WHERE h.maintenance_id = :id ORDER BY h.changed_at, h.history_id
                """, Map.of("id", id), (rs, i) -> new StatusHistoryItem(rs.getLong("history_id"), rs.getString("old_status"),
                rs.getString("new_status"), rs.getString("name"), Rows.time(rs, "changed_at")));
    }

    private static MaintenanceItem maintenance(ResultSet rs, int i) throws SQLException {
        return new MaintenanceItem(rs.getInt("maintenance_id"), rs.getInt("asset_id"), rs.getString("asset_tag"),
                rs.getString("asset_model"), rs.getString("maintenance_type"), rs.getString("status"),
                Rows.date(rs, "scheduled_date"), Rows.date(rs, "started_date"), Rows.date(rs, "completed_date"),
                Rows.integer(rs, "assigned_to_id"), rs.getString("assignee_name"), rs.getBigDecimal("cost"),
                rs.getBoolean("covered_by_warranty"), rs.getString("service_provider"), rs.getString("description"),
                rs.getString("parts_replaced"), Rows.integer(rs, "ticket_id"), Rows.integer(rs, "fault_id"),
                rs.getBoolean("overdue"), Rows.time(rs, "updated_at"));
    }

    // ------------------------------------------------------------------ arıza

    private static final String F_SELECT = """
            SELECT f.*, a.asset_tag, a.brand || ' ' || a.model AS asset_model,
                   e.first_name || ' ' || e.last_name AS reported_by_name
            """;
    private static final String F_FROM = """
              FROM fault_records f
              JOIN assets a ON a.asset_id = f.asset_id
              JOIN employees e ON e.employee_id = f.reported_by_id
             WHERE (CAST(:status AS varchar) IS NULL OR f.status = :status)
               AND (CAST(:open AS boolean) IS NULL OR (f.status IN ('OPEN','INVESTIGATING')) = :open)
               AND (CAST(:assetId AS integer) IS NULL OR f.asset_id = :assetId)
               AND (CAST(:severity AS varchar) IS NULL OR f.severity = :severity)
               AND (CAST(:q AS varchar) IS NULL OR a.asset_tag ILIKE :q OR f.description ILIKE :q OR f.cause ILIKE :q)
            """;

    public PageResponse<FaultItem> faults(String status, Boolean open, Integer assetId, String severity, String q,
                                          Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", status).addValue("open", open)
                .addValue("assetId", assetId).addValue("severity", severity).addValue("q", SqlPaging.like(q));
        return SqlPaging.page(jdbc, F_SELECT + F_FROM, "SELECT count(*)" + F_FROM, p, pageable,
                Map.of("reportedAt", "f.reported_at", "status", "f.status", "assetTag", "a.asset_tag"),
                "f.reported_at DESC, f.fault_id DESC", MaintenanceQueryRepository::fault);
    }

    public Optional<FaultItem> fault(Integer id) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", null).addValue("open", null).addValue("assetId", null)
                .addValue("severity", null).addValue("q", null).addValue("id", id);
        return jdbc.query(F_SELECT + F_FROM + " AND f.fault_id = :id", p, MaintenanceQueryRepository::fault).stream().findFirst();
    }

    private static FaultItem fault(ResultSet rs, int i) throws SQLException {
        return new FaultItem(rs.getInt("fault_id"), rs.getInt("asset_id"), rs.getString("asset_tag"),
                rs.getString("asset_model"), Rows.integer(rs, "ticket_id"), rs.getString("reported_by_name"),
                rs.getString("fault_type"), rs.getString("severity"), rs.getString("description"), rs.getString("cause"),
                rs.getString("action_taken"), rs.getString("status"), Rows.time(rs, "reported_at"),
                Rows.time(rs, "resolved_at"), rs.getString("resolution_note"));
    }

    // ------------------------------------------------------------------ garanti servis

    private static final String W_SELECT = """
            SELECT w.*, a.asset_tag, a.brand || ' ' || a.model AS asset_model, a.warranty_end_date,
                   s.name AS supplier_name, e.first_name || ' ' || e.last_name AS created_by_name
            """;
    private static final String W_FROM = """
              FROM warranty_service_records w
              JOIN assets a ON a.asset_id = w.asset_id
              LEFT JOIN suppliers s ON s.supplier_id = w.supplier_id
              JOIN employees e ON e.employee_id = w.created_by_id
             WHERE (CAST(:status AS varchar) IS NULL OR w.status = :status)
               AND (CAST(:assetId AS integer) IS NULL OR w.asset_id = :assetId)
               AND (CAST(:q AS varchar) IS NULL OR a.asset_tag ILIKE :q OR w.issue_description ILIKE :q OR s.name ILIKE :q)
            """;

    public PageResponse<WarrantyServiceItem> warrantyServices(String status, Integer assetId, String q, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", status).addValue("assetId", assetId)
                .addValue("q", SqlPaging.like(q));
        return SqlPaging.page(jdbc, W_SELECT + W_FROM, "SELECT count(*)" + W_FROM, p, pageable,
                Map.of("sentDate", "w.sent_date", "status", "w.status"), "w.sent_date DESC, w.warranty_service_id DESC",
                MaintenanceQueryRepository::warranty);
    }

    public Optional<WarrantyServiceItem> warrantyService(Integer id) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", null).addValue("assetId", null).addValue("q", null)
                .addValue("id", id);
        return jdbc.query(W_SELECT + W_FROM + " AND w.warranty_service_id = :id", p, MaintenanceQueryRepository::warranty)
                .stream().findFirst();
    }

    private static WarrantyServiceItem warranty(ResultSet rs, int i) throws SQLException {
        return new WarrantyServiceItem(rs.getInt("warranty_service_id"), rs.getInt("asset_id"), rs.getString("asset_tag"),
                rs.getString("asset_model"), Rows.integer(rs, "supplier_id"), rs.getString("supplier_name"),
                Rows.integer(rs, "ticket_id"), Rows.date(rs, "sent_date"), Rows.date(rs, "returned_date"),
                rs.getString("status"), rs.getBoolean("covered_by_warranty"), rs.getBigDecimal("cost"),
                rs.getString("issue_description"), rs.getString("result_note"), rs.getString("created_by_name"),
                Rows.date(rs, "warranty_end_date"));
    }
}
