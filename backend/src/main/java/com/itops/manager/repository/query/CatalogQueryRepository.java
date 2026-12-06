package com.itops.manager.repository.query;

import com.itops.manager.dto.CatalogDtos.CategoryItem;
import com.itops.manager.dto.CatalogDtos.PurchaseAsset;
import com.itops.manager.dto.CatalogDtos.PurchaseItem;
import com.itops.manager.dto.CatalogDtos.SupplierItem;
import com.itops.manager.dto.PageResponse;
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

/** Kategori / tedarikçi / satın alma okuma sorguları (sayılar ve toplamlar GROUP BY ile). */
@Repository
public class CatalogQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CategoryItem> categories() {
        return jdbc.query("""
                SELECT c.category_id, c.name, c.spec_type, c.maintenance_interval_days, count(a.asset_id) AS asset_count
                  FROM asset_categories c LEFT JOIN assets a ON a.category_id = c.category_id
                 GROUP BY c.category_id ORDER BY c.name
                """, (rs, i) -> new CategoryItem(rs.getInt("category_id"), rs.getString("name"),
                SpecType.valueOf(rs.getString("spec_type")), Rows.integer(rs, "maintenance_interval_days"),
                rs.getLong("asset_count")));
    }

    public long assetCountInCategory(Integer categoryId) {
        return jdbc.queryForObject("SELECT count(*) FROM assets WHERE category_id = :id", Map.of("id", categoryId), Long.class);
    }

    public List<SupplierItem> suppliers(String q, Boolean active) {
        return jdbc.query("""
                SELECT s.*, (SELECT count(*) FROM purchases p WHERE p.supplier_id = s.supplier_id) AS purchase_count
                  FROM suppliers s
                 WHERE (CAST(:q AS varchar) IS NULL OR s.name ILIKE :q OR s.contact_name ILIKE :q OR s.email ILIKE :q)
                   AND (CAST(:active AS boolean) IS NULL OR s.is_active = :active)
                 ORDER BY s.name
                """, new MapSqlParameterSource("q", SqlPaging.like(q)).addValue("active", active),
                (rs, i) -> new SupplierItem(rs.getInt("supplier_id"), rs.getString("name"), rs.getString("contact_name"),
                        rs.getString("phone"), rs.getString("email"), rs.getString("address"),
                        rs.getBoolean("is_active"), rs.getLong("purchase_count"), Rows.time(rs, "created_at")));
    }

    private static final String PURCHASE_SELECT = """
            SELECT p.purchase_id, p.supplier_id, s.name AS supplier_name, p.invoice_number, p.purchase_date, p.notes,
                   (SELECT count(*) FROM assets a WHERE a.purchase_id = p.purchase_id) AS asset_count,
                   (SELECT COALESCE(sum(a.purchase_price), 0) FROM assets a WHERE a.purchase_id = p.purchase_id) AS total_amount,
                   e.first_name || ' ' || e.last_name AS created_by_name, p.created_at
            """;
    private static final String PURCHASE_FROM = """
              FROM purchases p
              JOIN suppliers s ON s.supplier_id = p.supplier_id
              JOIN employees e ON e.employee_id = p.created_by_id
             WHERE (CAST(:supplierId AS integer) IS NULL OR p.supplier_id = :supplierId)
               AND (CAST(:q AS varchar) IS NULL OR p.invoice_number ILIKE :q OR s.name ILIKE :q)
            """;

    public PageResponse<PurchaseItem> purchases(Integer supplierId, String q, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("supplierId", supplierId).addValue("q", SqlPaging.like(q));
        return SqlPaging.page(jdbc, PURCHASE_SELECT + PURCHASE_FROM, "SELECT count(*)" + PURCHASE_FROM, p, pageable,
                Map.of("purchaseDate", "p.purchase_date", "invoiceNumber", "p.invoice_number", "supplierName", "s.name"),
                "p.purchase_date DESC, p.purchase_id DESC", CatalogQueryRepository::purchase);
    }

    public Optional<PurchaseItem> purchase(Integer purchaseId) {
        return jdbc.query(PURCHASE_SELECT + PURCHASE_FROM + " AND p.purchase_id = :id",
                new MapSqlParameterSource("supplierId", null).addValue("q", null).addValue("id", purchaseId),
                CatalogQueryRepository::purchase).stream().findFirst();
    }

    public List<PurchaseAsset> purchaseAssets(Integer purchaseId) {
        return jdbc.query("""
                SELECT a.asset_id, a.asset_tag, c.name AS category_name, a.brand, a.model, a.purchase_price, a.status
                  FROM assets a JOIN asset_categories c ON c.category_id = a.category_id
                 WHERE a.purchase_id = :id ORDER BY a.asset_tag
                """, Map.of("id", purchaseId), (rs, i) -> new PurchaseAsset(rs.getInt("asset_id"),
                rs.getString("asset_tag"), rs.getString("category_name"), rs.getString("brand"), rs.getString("model"),
                rs.getBigDecimal("purchase_price"), rs.getString("status")));
    }

    private static PurchaseItem purchase(ResultSet rs, int i) throws SQLException {
        return new PurchaseItem(rs.getInt("purchase_id"), rs.getInt("supplier_id"), rs.getString("supplier_name"),
                rs.getString("invoice_number"), Rows.date(rs, "purchase_date"), rs.getString("notes"),
                rs.getLong("asset_count"), rs.getBigDecimal("total_amount"), rs.getString("created_by_name"),
                Rows.time(rs, "created_at"));
    }
}
