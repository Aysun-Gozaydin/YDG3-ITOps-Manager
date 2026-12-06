package com.itops.manager.repository.query;

import com.itops.manager.dto.AssetDtos.AssetDetail;
import com.itops.manager.dto.AssetDtos.AssetListItem;
import com.itops.manager.dto.AssetDtos.LocationItem;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.PhysicalCondition;
import com.itops.manager.entity.SpecType;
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
 * Cihaz okuma sorguları (JDBC). Tek SQL'de cihaz + kategori + ortak departman + aktif zimmet sahibi
 * + güncel konum + garanti durumu (v_warranty_status ile aynı CASE) gelir.
 */
@Repository
public class AssetQueryRepository {

    private static final String FROM = """
             FROM assets a
             JOIN asset_categories c ON c.category_id = a.category_id
             LEFT JOIN departments d ON d.department_id = a.department_id
             LEFT JOIN assignments asg ON asg.asset_id = a.asset_id AND asg.returned_at IS NULL
             LEFT JOIN employees h ON h.employee_id = asg.employee_id
             LEFT JOIN asset_location_history l ON l.asset_id = a.asset_id AND l.valid_to IS NULL
            """;

    private static final String WARRANTY_STATE = """
            CASE WHEN a.warranty_end_date IS NULL THEN 'NO_WARRANTY'
                 WHEN a.warranty_end_date < CURRENT_DATE THEN 'EXPIRED'
                 WHEN a.warranty_end_date - CURRENT_DATE <= 60 THEN 'EXPIRING_SOON'
                 ELSE 'ACTIVE' END""";

    private static final String LIST_COLUMNS = """
            SELECT a.asset_id, a.asset_tag, a.category_id, c.name AS category_name, a.spec_type, a.brand, a.model,
                   a.serial_number, a.status, a.physical_condition, a.department_id, d.name AS department_name,
                   h.employee_id AS holder_id, h.first_name || ' ' || h.last_name AS holder_name,
                   concat_ws(' / ', l.building, l.floor, l.room) AS location,
                   a.warranty_end_date, """ + WARRANTY_STATE + " AS warranty_state";

    private static final String WHERE = """
             WHERE (CAST(:status AS varchar) IS NULL OR a.status = :status)
               AND (CAST(:categoryId AS integer) IS NULL OR a.category_id = :categoryId)
               AND (CAST(:departmentId AS integer) IS NULL OR a.department_id = :departmentId
                    OR h.department_id = :departmentId)
               AND (CAST(:holderId AS integer) IS NULL OR h.employee_id = :holderId)
               AND (CAST(:q AS varchar) IS NULL OR a.asset_tag ILIKE :q OR a.brand ILIKE :q OR a.model ILIKE :q
                    OR a.serial_number ILIKE :q OR (h.first_name || ' ' || h.last_name) ILIKE :q)
            """;

    private static final Map<String, String> SORT = Map.of(
            "assetTag", "a.asset_tag",
            "brand", "a.brand",
            "model", "a.model",
            "status", "a.status",
            "categoryName", "c.name",
            "holderName", "holder_name",
            "warrantyEndDate", "a.warranty_end_date",
            "createdAt", "a.created_at");

    private final NamedParameterJdbcTemplate jdbc;

    public AssetQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<AssetListItem> search(AssetStatus status, Integer categoryId, Integer departmentId,
                                              Integer holderId, String q, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("status", status == null ? null : status.name())
                .addValue("categoryId", categoryId)
                .addValue("departmentId", departmentId)
                .addValue("holderId", holderId)
                .addValue("q", SqlPaging.like(q));
        return SqlPaging.page(jdbc, LIST_COLUMNS + FROM + WHERE, "SELECT count(*)" + FROM + WHERE, p, pageable,
                SORT, "a.asset_tag", AssetQueryRepository::listItem);
    }

    /** Çalışanın şu an zimmetindeki cihazlar ("Cihazlarım"). */
    public List<AssetListItem> heldBy(Integer employeeId) {
        return jdbc.query(LIST_COLUMNS + FROM + " WHERE h.employee_id = :e ORDER BY a.asset_tag",
                Map.of("e", employeeId), AssetQueryRepository::listItem);
    }

    public Optional<AssetDetail> detail(Integer assetId, Map<String, Object> specs) {
        String sql = """
                SELECT a.*, c.name AS category_name, d.name AS department_name,
                       p.invoice_number, p.purchase_date, s.supplier_id, s.name AS supplier_name,
                       """ + WARRANTY_STATE + """
                 AS warranty_state,
                       a.warranty_end_date - CURRENT_DATE AS warranty_days_left,
                       h.employee_id AS holder_id, h.first_name || ' ' || h.last_name AS holder_name,
                       asg.assignment_id, asg.assigned_at, asg.acknowledged_at,
                       l.location_id, l.building, l.floor, l.room, l.valid_from, l.valid_to, l.changed_by_id,
                       cb.first_name || ' ' || cb.last_name AS changed_by_name, l.note,
                       fn_asset_total_maintenance_cost(a.asset_id) AS total_cost
                """ + FROM + """
                 LEFT JOIN purchases p ON p.purchase_id = a.purchase_id
                 LEFT JOIN suppliers s ON s.supplier_id = p.supplier_id
                 LEFT JOIN employees cb ON cb.employee_id = l.changed_by_id
                 WHERE a.asset_id = :id
                """;
        List<AssetDetail> rows = jdbc.query(sql, Map.of("id", assetId), (rs, i) -> new AssetDetail(
                rs.getInt("asset_id"), rs.getString("asset_tag"), rs.getInt("category_id"),
                rs.getString("category_name"), SpecType.valueOf(rs.getString("spec_type")),
                Rows.integer(rs, "department_id"), rs.getString("department_name"),
                Rows.integer(rs, "purchase_id"), rs.getString("invoice_number"), Rows.date(rs, "purchase_date"),
                Rows.integer(rs, "supplier_id"), rs.getString("supplier_name"),
                rs.getString("brand"), rs.getString("model"), rs.getString("serial_number"),
                rs.getBigDecimal("purchase_price"), Rows.date(rs, "warranty_start_date"),
                Rows.date(rs, "warranty_end_date"), rs.getString("warranty_state"),
                Rows.integer(rs, "warranty_days_left"),
                PhysicalCondition.valueOf(rs.getString("physical_condition")),
                AssetStatus.valueOf(rs.getString("status")), rs.getString("notes"),
                Rows.integer(rs, "holder_id"), rs.getString("holder_name"), Rows.integer(rs, "assignment_id"),
                Rows.time(rs, "assigned_at"), Rows.time(rs, "acknowledged_at"),
                Rows.integer(rs, "location_id") == null ? null : location(rs),
                rs.getBigDecimal("total_cost"), specs,
                Rows.time(rs, "created_at"), Rows.time(rs, "updated_at")));
        return rows.stream().findFirst();
    }

    public List<LocationItem> locations(Integer assetId) {
        return jdbc.query("""
                SELECT l.location_id, l.building, l.floor, l.room, l.valid_from, l.valid_to, l.changed_by_id,
                       e.first_name || ' ' || e.last_name AS changed_by_name, l.note
                  FROM asset_location_history l
                  JOIN employees e ON e.employee_id = l.changed_by_id
                 WHERE l.asset_id = :id
                 ORDER BY l.valid_from DESC, l.location_id DESC
                """, Map.of("id", assetId), (rs, i) -> location(rs));
    }

    public Optional<LocationItem> currentLocation(Integer assetId) {
        return locations(assetId).stream().filter(l -> l.validTo() == null).findFirst();
    }

    /** Konum ekler; önceki açık konumu trigger (fn_location_close_previous) kapatır. */
    public int insertLocation(Integer assetId, String building, String floor, String room, Integer changedById,
                              String note) {
        return jdbc.queryForObject("""
                INSERT INTO asset_location_history (asset_id, building, floor, room, changed_by_id, note)
                VALUES (:asset, :building, :floor, :room, :by, :note) RETURNING location_id
                """, new MapSqlParameterSource().addValue("asset", assetId).addValue("building", building)
                .addValue("floor", floor).addValue("room", room).addValue("by", changedById).addValue("note", note),
                Integer.class);
    }

    private static LocationItem location(ResultSet rs) throws SQLException {
        return new LocationItem(rs.getInt("location_id"), rs.getString("building"), rs.getString("floor"),
                rs.getString("room"), Rows.time(rs, "valid_from"), Rows.time(rs, "valid_to"),
                Rows.integer(rs, "changed_by_id"), rs.getString("changed_by_name"), rs.getString("note"));
    }

    private static AssetListItem listItem(ResultSet rs, int i) throws SQLException {
        String location = rs.getString("location");
        return new AssetListItem(rs.getInt("asset_id"), rs.getString("asset_tag"), rs.getInt("category_id"),
                rs.getString("category_name"), SpecType.valueOf(rs.getString("spec_type")), rs.getString("brand"),
                rs.getString("model"), rs.getString("serial_number"), AssetStatus.valueOf(rs.getString("status")),
                PhysicalCondition.valueOf(rs.getString("physical_condition")), Rows.integer(rs, "department_id"),
                rs.getString("department_name"), Rows.integer(rs, "holder_id"), rs.getString("holder_name"),
                location == null || location.isEmpty() ? null : location, Rows.date(rs, "warranty_end_date"),
                rs.getString("warranty_state"));
    }
}
