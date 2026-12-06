package com.itops.manager.repository.query;

import com.itops.manager.dto.AssignmentDtos.AssignmentItem;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.PhysicalCondition;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Zimmet sorguları ve DB fonksiyon çağrıları.
 * Yazma YALNIZCA saklı fonksiyonlarla: fn_assign_asset, fn_return_asset, fn_transfer_asset (04_functions.sql).
 * Kurallar (AVAILABLE, ortak cihaz, aktif çalışan, tek aktif zimmet, durum senkronu) trigger/index'tedir.
 * Aktif zimmet listesi v_active_assignments view'indan okunur.
 */
@Repository
public class AssignmentQueryRepository {

    private static final String SELECT = """
            SELECT asg.assignment_id, a.asset_id, a.asset_tag, c.name AS category_name, a.brand, a.model,
                   a.status AS asset_status, e.employee_id, e.first_name || ' ' || e.last_name AS employee_name,
                   d.name AS department_name, asg.assigned_at, ab.first_name || ' ' || ab.last_name AS assigned_by_name,
                   asg.delivery_condition, asg.acknowledged_at, asg.returned_at,
                   rb.first_name || ' ' || rb.last_name AS returned_by_name, asg.return_type, asg.return_condition,
                   asg.damage_description, asg.notes, a.serial_number, e.job_title
              FROM assignments asg
              JOIN assets a ON a.asset_id = asg.asset_id
              JOIN asset_categories c ON c.category_id = a.category_id
              JOIN employees e ON e.employee_id = asg.employee_id
              JOIN departments d ON d.department_id = e.department_id
              JOIN employees ab ON ab.employee_id = asg.assigned_by_id
              LEFT JOIN employees rb ON rb.employee_id = asg.returned_by_id
            """;

    private static final Map<String, String> SORT = Map.of(
            "assignedAt", "asg.assigned_at", "returnedAt", "asg.returned_at", "assetTag", "a.asset_tag",
            "employeeName", "employee_name");

    private final NamedParameterJdbcTemplate jdbc;

    public AssignmentQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * active=true: v_active_assignments (yalnızca aktif zimmetler, view'daki JOIN'ler);
     * active=false: iade edilmiş geçmiş; null: hepsi.
     */
    public PageResponse<AssignmentItem> search(Boolean active, Integer employeeId, Integer assetId, String q,
                                               Pageable pageable) {
        String where = """
                 WHERE (CAST(:active AS boolean) IS NULL OR (asg.returned_at IS NULL) = :active)
                   AND (CAST(:employeeId AS integer) IS NULL OR asg.employee_id = :employeeId)
                   AND (CAST(:assetId AS integer) IS NULL OR asg.asset_id = :assetId)
                   AND (CAST(:q AS varchar) IS NULL OR a.asset_tag ILIKE :q OR a.brand ILIKE :q OR a.model ILIKE :q
                        OR (e.first_name || ' ' || e.last_name) ILIKE :q)
                """;
        if (Boolean.TRUE.equals(active)) {
            // Aktif zimmetler: rapor view'i üzerinden (v_active_assignments) filtrelenir.
            where += " AND asg.assignment_id IN (SELECT assignment_id FROM v_active_assignments)";
        }
        MapSqlParameterSource p = new MapSqlParameterSource("active", active).addValue("employeeId", employeeId)
                .addValue("assetId", assetId).addValue("q", SqlPaging.like(q));
        String from = SELECT.substring(SELECT.indexOf("FROM"));
        return SqlPaging.page(jdbc, SELECT + where, "SELECT count(*) " + from + where, p, pageable, SORT,
                "asg.assigned_at DESC, asg.assignment_id DESC", AssignmentQueryRepository::item);
    }

    public List<AssignmentItem> byAsset(Integer assetId) {
        return jdbc.query(SELECT + " WHERE asg.asset_id = :id ORDER BY asg.assigned_at DESC, asg.assignment_id DESC",
                Map.of("id", assetId), AssignmentQueryRepository::item);
    }

    public List<AssignmentItem> byEmployee(Integer employeeId) {
        return jdbc.query(SELECT + " WHERE asg.employee_id = :id ORDER BY (asg.returned_at IS NULL) DESC, "
                + "asg.assigned_at DESC, asg.assignment_id DESC", Map.of("id", employeeId), AssignmentQueryRepository::item);
    }

    public Optional<AssignmentItem> find(Integer assignmentId) {
        return jdbc.query(SELECT + " WHERE asg.assignment_id = :id", Map.of("id", assignmentId),
                AssignmentQueryRepository::item).stream().findFirst();
    }

    // -------------------------------------------------------------- saklı fonksiyonlar

    public int assign(Integer assetId, Integer employeeId, Integer byId, PhysicalCondition condition, String notes) {
        return jdbc.queryForObject("SELECT fn_assign_asset(:asset, :emp, :by, :cond, :notes)",
                new MapSqlParameterSource("asset", assetId).addValue("emp", employeeId).addValue("by", byId)
                        .addValue("cond", condition.name()).addValue("notes", notes), Integer.class);
    }

    public void returnAsset(Integer assignmentId, Integer byId, PhysicalCondition condition, String damage) {
        jdbc.queryForObject("SELECT fn_return_asset(:id, :by, 'RETURN', :cond, :dmg)::text",
                new MapSqlParameterSource("id", assignmentId).addValue("by", byId).addValue("cond", condition.name())
                        .addValue("dmg", damage), String.class);
    }

    public int transfer(Integer assetId, Integer newEmployeeId, Integer byId, PhysicalCondition condition, String damage) {
        return jdbc.queryForObject("SELECT fn_transfer_asset(:asset, :emp, :by, :cond, :dmg)",
                new MapSqlParameterSource("asset", assetId).addValue("emp", newEmployeeId).addValue("by", byId)
                        .addValue("cond", condition.name()).addValue("dmg", damage), Integer.class);
    }

    /** Çalışanın kendi aktif ve henüz onaylanmamış zimmetini onaylar. Etkilenen satır sayısı (0/1). */
    public int acknowledge(Integer assignmentId, Integer employeeId) {
        return jdbc.update("""
                UPDATE assignments SET acknowledged_at = now()
                 WHERE assignment_id = :id AND employee_id = :emp AND returned_at IS NULL AND acknowledged_at IS NULL
                """, Map.of("id", assignmentId, "emp", employeeId));
    }

    private static AssignmentItem item(ResultSet rs, int i) throws SQLException {
        String rc = rs.getString("return_condition");
        return new AssignmentItem(rs.getInt("assignment_id"), rs.getInt("asset_id"), rs.getString("asset_tag"),
                rs.getString("category_name"), rs.getString("brand"), rs.getString("model"), rs.getString("asset_status"),
                rs.getInt("employee_id"), rs.getString("employee_name"), rs.getString("department_name"),
                Rows.time(rs, "assigned_at"), rs.getString("assigned_by_name"),
                PhysicalCondition.valueOf(rs.getString("delivery_condition")), Rows.time(rs, "acknowledged_at"),
                Rows.time(rs, "returned_at"), rs.getString("returned_by_name"), rs.getString("return_type"),
                rc == null ? null : PhysicalCondition.valueOf(rc), rs.getString("damage_description"), rs.getString("notes"),
                rs.getString("serial_number"), rs.getString("job_title"));
    }
}
