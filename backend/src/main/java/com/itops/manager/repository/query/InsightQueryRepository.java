package com.itops.manager.repository.query;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Analiz sorguları (salt okunur, şema değişikliği yok):
 *   1) riskScores      -> cihaz sağlık/risk skoru ve yenileme önerisi (CTE zinciri, kural kural puan)
 *   2) departmentCosts -> departman bazlı bakım maliyeti (fn_asset_total_maintenance_cost + GROUP BY)
 *   3) timeline        -> bir cihazın yaşam döngüsü (7 tablonun olaylarını UNION ALL ile tek kronolojik akışta birleştirir)
 * Sonuç satırları sütun adları camelCase olan Map'lerdir (rapor DTO'su).
 */
@Repository
public class InsightQueryRepository {

    /** Risk seviyesi eşikleri (puan): 60 ve üstü yüksek, 35-59 orta, altı düşük. */
    public static final int HIGH_RISK = 60;
    public static final int MEDIUM_RISK = 35;

    private final NamedParameterJdbcTemplate jdbc;

    public InsightQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Cihaz risk skoru (0-100). Açıklanabilir olsun diye her kural ayrı bir sütunda puan verir:
     *   yaş (en fazla 30)          : 2 yıl 8, 3 yıl 15, 4 yıl 22, 5+ yıl 30
     *   son 12 ay arıza (en fazla 30): arıza başına 10
     *   garanti (en fazla 15)      : yok 10, 60 gün içinde bitiyor 8, bitmiş 15
     *   geciken bakım (10)         : tarihi geçmiş ama başlamamış (PLANNED) bakım varsa
     *   bakım maliyeti (en fazla 15): toplam bakım/servis maliyeti alış fiyatının %25'i 8, %50'si 15
     * Emekli cihazlar hariçtir. assetId verilirse yalnızca o cihaz döner.
     */
    public List<Map<String, Object>> riskScores(Integer assetId, String level, int limit) {
        String sql = """
                WITH base AS (                       -- değerlendirilecek cihazlar ve kullanım başlangıcı
                    SELECT a.asset_id, a.asset_tag, a.brand, a.model, c.name AS category_name, a.status,
                           a.purchase_price, a.warranty_end_date,
                           COALESCE(p.purchase_date, a.created_at::date) AS since_date
                      FROM assets a
                      JOIN asset_categories c ON c.category_id = a.category_id
                      LEFT JOIN purchases p ON p.purchase_id = a.purchase_id
                     WHERE a.status <> 'RETIRED'
                       AND (CAST(:assetId AS integer) IS NULL OR a.asset_id = :assetId)
                ),
                recent_faults AS (                   -- son 12 aydaki arıza sayısı (GROUP BY)
                    SELECT asset_id, count(*) AS fault_count
                      FROM fault_records
                     WHERE reported_at >= now() - INTERVAL '12 months'
                     GROUP BY asset_id
                ),
                overdue AS (                         -- tarihi geçmiş planlı bakımı olan cihazlar
                    SELECT DISTINCT asset_id FROM maintenance_records
                     WHERE status = 'PLANNED' AND scheduled_date < CURRENT_DATE
                ),
                facts AS (                           -- ham bilgiler (puan öncesi)
                    SELECT b.*,
                           round((CURRENT_DATE - b.since_date) / 365.0, 1) AS age_years,
                           COALESCE(f.fault_count, 0) AS fault_count,
                           (o.asset_id IS NOT NULL) AS has_overdue_maintenance,
                           fn_asset_total_maintenance_cost(b.asset_id) AS maintenance_cost
                      FROM base b
                      LEFT JOIN recent_faults f ON f.asset_id = b.asset_id
                      LEFT JOIN overdue o ON o.asset_id = b.asset_id
                ),
                points AS (                          -- her kuralın puanı ayrı sütunda (açıklanabilirlik)
                    SELECT x.*,
                           CASE WHEN age_years >= 5 THEN 30 WHEN age_years >= 4 THEN 22
                                WHEN age_years >= 3 THEN 15 WHEN age_years >= 2 THEN 8 ELSE 0 END AS age_points,
                           LEAST(fault_count * 10, 30) AS fault_points,
                           CASE WHEN warranty_end_date IS NULL THEN 10
                                WHEN warranty_end_date < CURRENT_DATE THEN 15
                                WHEN warranty_end_date <= CURRENT_DATE + 60 THEN 8 ELSE 0 END AS warranty_points,
                           CASE WHEN has_overdue_maintenance THEN 10 ELSE 0 END AS maintenance_points,
                           CASE WHEN purchase_price > 0 AND maintenance_cost >= purchase_price * 0.5 THEN 15
                                WHEN purchase_price > 0 AND maintenance_cost >= purchase_price * 0.25 THEN 8
                                ELSE 0 END AS cost_points
                      FROM facts x
                ),
                scored AS (                          -- toplam puan ve seviye
                    SELECT p.*,
                           age_points + fault_points + warranty_points + maintenance_points + cost_points AS risk_score
                      FROM points p
                )
                SELECT s.*,
                       CASE WHEN risk_score >= :high THEN 'HIGH' WHEN risk_score >= :medium THEN 'MEDIUM' ELSE 'LOW' END
                           AS risk_level
                  FROM scored s
                 WHERE CAST(:level AS varchar) IS NULL
                    OR :level = CASE WHEN risk_score >= :high THEN 'HIGH' WHEN risk_score >= :medium THEN 'MEDIUM' ELSE 'LOW' END
                 ORDER BY risk_score DESC, asset_tag
                 LIMIT :limit
                """;
        MapSqlParameterSource p = new MapSqlParameterSource("assetId", assetId).addValue("level", level)
                .addValue("limit", limit).addValue("high", HIGH_RISK).addValue("medium", MEDIUM_RISK);
        return jdbc.query(sql, p, ReportQueryRepository.MAPPER);
    }

    /** Risk seviyesi başına cihaz sayısı (özet kartları için). */
    public List<Map<String, Object>> riskLevelCounts() {
        return riskScores(null, null, 100_000).stream()
                .collect(Collectors.groupingBy(r -> (String) r.get("riskLevel"), LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .map(e -> Map.<String, Object>of("riskLevel", e.getKey(), "count", e.getValue()))
                .toList();
    }

    /**
     * Departman bazlı maliyet. Cihazın departmanı: ortak kullanım cihazında kendi departmanı, kişisel cihazda
     * şu an zimmetli olduğu çalışanın departmanı, ikisi de yoksa "Depoda / atanmamış". Emekli cihazlar hariç.
     * Bakım maliyeti fn_asset_total_maintenance_cost ile hesaplanır (garanti dışı bakım + ücretli servis).
     */
    public List<Map<String, Object>> departmentCosts() {
        return jdbc.query("""
                WITH asset_department AS (
                    SELECT a.asset_id, a.purchase_price,
                           COALESCE(a.department_id, e.department_id) AS department_id,
                           fn_asset_total_maintenance_cost(a.asset_id) AS maintenance_cost
                      FROM assets a
                      LEFT JOIN assignments s ON s.asset_id = a.asset_id AND s.returned_at IS NULL
                      LEFT JOIN employees e ON e.employee_id = s.employee_id
                     WHERE a.status <> 'RETIRED'
                )
                SELECT COALESCE(d.name, 'Depoda / atanmamış') AS department,
                       count(*) AS asset_count,
                       COALESCE(sum(ad.purchase_price), 0) AS purchase_value,
                       sum(ad.maintenance_cost) AS maintenance_cost,
                       round(sum(ad.maintenance_cost) / count(*), 2) AS cost_per_asset,
                       round(100.0 * sum(ad.maintenance_cost) / NULLIF(sum(ad.purchase_price), 0), 1) AS maintenance_ratio
                  FROM asset_department ad
                  LEFT JOIN departments d ON d.department_id = ad.department_id
                 GROUP BY d.name
                 ORDER BY maintenance_cost DESC, department
                """, Map.of(), ReportQueryRepository.MAPPER);
    }

    /**
     * Cihazın yaşam döngüsü: satın alma, zimmet/iade/devir, konum, arıza, bakım durum geçmişi, garanti servisi ve
     * talepler tek kronolojik akışta (yeniden eskiye). Her satır: eventTime, eventType, actorName, subject,
     * fromValue, toValue, note. Metinleri arayüz Türkçeleştirir (SQL yalnızca veriyi verir).
     * seq: aynı anda olan olaylarda sıra (devirde önce iade, sonra yeni zimmet).
     */
    public List<Map<String, Object>> timeline(Integer assetId) {
        return jdbc.query("""
                SELECT * FROM (
                    SELECT a.created_at AS event_time, 0 AS seq, 'CREATED' AS event_type, NULL::text AS actor_name,
                           concat_ws(' · ', s.name, p.invoice_number) AS subject,
                           NULL::text AS from_value, NULL::text AS to_value, NULL::text AS note
                      FROM assets a
                      LEFT JOIN purchases p ON p.purchase_id = a.purchase_id
                      LEFT JOIN suppliers s ON s.supplier_id = p.supplier_id
                     WHERE a.asset_id = :id
                    UNION ALL
                    SELECT asg.assigned_at, 2, 'ASSIGNED', ab.first_name || ' ' || ab.last_name,
                           e.first_name || ' ' || e.last_name, NULL, asg.delivery_condition, asg.notes
                      FROM assignments asg
                      JOIN employees e ON e.employee_id = asg.employee_id
                      JOIN employees ab ON ab.employee_id = asg.assigned_by_id
                     WHERE asg.asset_id = :id
                    UNION ALL
                    SELECT asg.returned_at, 1, CASE asg.return_type WHEN 'TRANSFER' THEN 'TRANSFERRED' ELSE 'RETURNED' END,
                           rb.first_name || ' ' || rb.last_name, e.first_name || ' ' || e.last_name,
                           NULL, asg.return_condition, asg.damage_description
                      FROM assignments asg
                      JOIN employees e ON e.employee_id = asg.employee_id
                      JOIN employees rb ON rb.employee_id = asg.returned_by_id
                     WHERE asg.asset_id = :id AND asg.returned_at IS NOT NULL
                    UNION ALL
                    SELECT l.valid_from, 3, 'LOCATION', c.first_name || ' ' || c.last_name,
                           concat_ws(' / ', l.building, l.floor, l.room), NULL, NULL, l.note
                      FROM asset_location_history l
                      JOIN employees c ON c.employee_id = l.changed_by_id
                     WHERE l.asset_id = :id
                    UNION ALL
                    SELECT f.reported_at, 4, 'FAULT', r.first_name || ' ' || r.last_name, f.description, NULL, f.severity, f.cause
                      FROM fault_records f
                      JOIN employees r ON r.employee_id = f.reported_by_id
                     WHERE f.asset_id = :id
                    UNION ALL
                    SELECT f.resolved_at, 5, 'FAULT_CLOSED', NULL, f.description, NULL, f.status, f.resolution_note
                      FROM fault_records f
                     WHERE f.asset_id = :id AND f.resolved_at IS NOT NULL
                    UNION ALL
                    SELECT h.changed_at, 6, 'MAINTENANCE', c.first_name || ' ' || c.last_name, m.maintenance_type,
                           h.old_status, h.new_status, CASE WHEN h.new_status = 'COMPLETED' THEN m.description END
                      FROM maintenance_status_history h
                      JOIN maintenance_records m ON m.maintenance_id = h.maintenance_id
                      JOIN employees c ON c.employee_id = h.changed_by_id
                     WHERE m.asset_id = :id
                    UNION ALL
                    SELECT w.sent_date::timestamptz, 7, 'WARRANTY_SENT', c.first_name || ' ' || c.last_name, s.name,
                           NULL, NULL, w.issue_description
                      FROM warranty_service_records w
                      JOIN employees c ON c.employee_id = w.created_by_id
                      LEFT JOIN suppliers s ON s.supplier_id = w.supplier_id
                     WHERE w.asset_id = :id
                    UNION ALL
                    SELECT w.returned_date::timestamptz, 8, 'WARRANTY_RETURNED', NULL, s.name, NULL, w.status, w.result_note
                      FROM warranty_service_records w
                      LEFT JOIN suppliers s ON s.supplier_id = w.supplier_id
                     WHERE w.asset_id = :id AND w.returned_date IS NOT NULL
                    UNION ALL
                    SELECT t.created_at, 9, 'TICKET', q.first_name || ' ' || q.last_name, '#' || t.ticket_id || ' ' || t.title,
                           NULL, t.status, NULL
                      FROM support_tickets t
                      JOIN employees q ON q.employee_id = t.requester_id
                     WHERE t.asset_id = :id
                ) events
                ORDER BY event_time DESC, seq DESC
                """, Map.of("id", assetId), ReportQueryRepository.MAPPER);
    }
}
