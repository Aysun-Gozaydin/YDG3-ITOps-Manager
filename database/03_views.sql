-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 03_views.sql
-- Raporlama view'ları. Her biri gerçek bir ekran/rapor ihtiyacını karşılar.
-- View'lar veri saklamaz; her çağrıda güncel veriden hesaplanır.
-- =====================================================================

-- ---------------------------------------------------------------------
-- v_active_assignments: "Şu an hangi cihaz kimde?" (JOIN)
-- Kullanım: Admin/IT zimmet listesi; Employee ekranı bu view'ı employee_id ile filtreler.
-- ---------------------------------------------------------------------
CREATE VIEW v_active_assignments AS
SELECT asg.assignment_id,
       a.asset_id,
       a.asset_tag,
       c.name                              AS category_name,
       a.brand,
       a.model,
       a.status                            AS asset_status,
       e.employee_id,
       e.first_name || ' ' || e.last_name  AS employee_name,
       d.name                              AS department_name,
       asg.assigned_at,
       asg.acknowledged_at,
       asg.delivery_condition
FROM assignments asg
JOIN assets a            ON a.asset_id = asg.asset_id
JOIN asset_categories c  ON c.category_id = a.category_id
JOIN employees e         ON e.employee_id = asg.employee_id
JOIN departments d       ON d.department_id = e.department_id
WHERE asg.returned_at IS NULL;

-- ---------------------------------------------------------------------
-- v_open_tickets: kapanmamış talepler (RESOLVED/CLOSED hariç), yaşı ile
-- Kullanım: IT personelinin iş listesi; öncelik sırası CASE ile verilir.
-- ---------------------------------------------------------------------
CREATE VIEW v_open_tickets AS
SELECT t.ticket_id,
       t.title,
       t.category,
       t.priority,
       t.status,
       req.first_name || ' ' || req.last_name AS requester_name,
       asg.first_name || ' ' || asg.last_name AS assignee_name,
       a.asset_tag,
       t.created_at,
       now() - t.created_at                   AS age
FROM support_tickets t
JOIN employees req       ON req.employee_id = t.requester_id
LEFT JOIN employees asg  ON asg.employee_id = t.assigned_to_id
LEFT JOIN assets a       ON a.asset_id = t.asset_id
WHERE t.status IN ('OPEN', 'IN_PROGRESS', 'WAITING')
ORDER BY CASE t.priority WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'MEDIUM' THEN 3 ELSE 4 END,
         t.created_at;

-- ---------------------------------------------------------------------
-- v_warranty_status: garanti durumu (CASE). Emekli cihazlar hariç.
-- EXPIRING_SOON = bitişe 60 gün veya daha az kaldı.
-- ---------------------------------------------------------------------
CREATE VIEW v_warranty_status AS
SELECT a.asset_id,
       a.asset_tag,
       a.brand,
       a.model,
       a.warranty_start_date,
       a.warranty_end_date,
       a.warranty_end_date - CURRENT_DATE AS days_left,
       CASE
           WHEN a.warranty_end_date IS NULL                  THEN 'NO_WARRANTY'
           WHEN a.warranty_end_date < CURRENT_DATE           THEN 'EXPIRED'
           WHEN a.warranty_end_date - CURRENT_DATE <= 60     THEN 'EXPIRING_SOON'
           ELSE 'ACTIVE'
       END AS warranty_state
FROM assets a
WHERE a.status <> 'RETIRED';

-- ---------------------------------------------------------------------
-- v_department_asset_distribution: departman bazında cihaz dağılımı (CTE + GROUP BY)
--  PERSONAL   : aktif zimmet üzerinden çalışanın departmanı
--  SHARED     : assets.department_id dolu (Ortak Kullanım)
--  UNASSIGNED : kişisel olup şu an zimmeti olmayan cihaz (departmansız, 'Atanmamış')
-- Emekli cihazlar sayılmaz.
-- ---------------------------------------------------------------------
CREATE VIEW v_department_asset_distribution AS
WITH classified AS (
    SELECT a.asset_id,
           CASE WHEN a.department_id IS NOT NULL THEN 'SHARED'
                WHEN asg.assignment_id IS NOT NULL THEN 'PERSONAL'
                ELSE 'UNASSIGNED' END AS usage_type,
           COALESCE(a.department_id, e.department_id) AS department_id
    FROM assets a
    LEFT JOIN assignments asg ON asg.asset_id = a.asset_id AND asg.returned_at IS NULL
    LEFT JOIN employees e     ON e.employee_id = asg.employee_id
    WHERE a.status <> 'RETIRED'
)
SELECT COALESCE(d.name, 'Atanmamış') AS department_name,
       cl.usage_type,
       COUNT(*)                     AS asset_count
FROM classified cl
LEFT JOIN departments d ON d.department_id = cl.department_id
GROUP BY d.name, cl.usage_type;

-- ---------------------------------------------------------------------
-- v_asset_current_location: güncel konum (valid_to IS NULL)
-- ---------------------------------------------------------------------
CREATE VIEW v_asset_current_location AS
SELECT a.asset_id,
       a.asset_tag,
       l.building,
       l.floor,
       l.room,
       l.valid_from AS since
FROM assets a
LEFT JOIN asset_location_history l ON l.asset_id = a.asset_id AND l.valid_to IS NULL
WHERE a.status <> 'RETIRED';

-- ---------------------------------------------------------------------
-- v_maintenance_schedule: planlı + açık bakımlar, gecikme bilgisi ile
-- ---------------------------------------------------------------------
CREATE VIEW v_maintenance_schedule AS
SELECT m.maintenance_id,
       a.asset_tag,
       m.maintenance_type,
       m.status,
       m.scheduled_date,
       m.scheduled_date - CURRENT_DATE AS days_until,
       (m.status = 'PLANNED' AND m.scheduled_date < CURRENT_DATE) AS is_overdue,
       e.first_name || ' ' || e.last_name AS assignee_name
FROM maintenance_records m
JOIN assets a           ON a.asset_id = m.asset_id
LEFT JOIN employees e   ON e.employee_id = m.assigned_to_id
WHERE m.status IN ('PLANNED', 'IN_PROGRESS', 'WAITING');

-- ---------------------------------------------------------------------
-- v_maintenance_due_by_interval: kategori bakım periyodu (asset_categories.maintenance_interval_days)
-- ile son tamamlanan önleyici bakımdan "bir sonraki bakım" tarihini hesaplar (CTE).
-- Hiç bakım yapılmamışsa başlangıç = satın alma tarihi, yoksa kayıt tarihi.
-- Yeni bakım planlamayı hatırlatır; zaten PLANNED/açık kaydı olan cihazlar has_pending_plan ile işaretlenir.
-- ---------------------------------------------------------------------
CREATE VIEW v_maintenance_due_by_interval AS
WITH last_done AS (
    SELECT asset_id, MAX(completed_date) AS last_completed
    FROM maintenance_records
    WHERE maintenance_type = 'PREVENTIVE' AND status = 'COMPLETED'
    GROUP BY asset_id
)
SELECT a.asset_id,
       a.asset_tag,
       c.name AS category_name,
       c.maintenance_interval_days,
       COALESCE(ld.last_completed, p.purchase_date, a.created_at::date) AS base_date,
       COALESCE(ld.last_completed, p.purchase_date, a.created_at::date)
           + c.maintenance_interval_days AS next_due_date,
       CURRENT_DATE - (COALESCE(ld.last_completed, p.purchase_date, a.created_at::date)
           + c.maintenance_interval_days) AS days_overdue,   -- negatif = henüz gelmedi
       EXISTS (SELECT 1 FROM maintenance_records m
               WHERE m.asset_id = a.asset_id
                 AND m.status IN ('PLANNED', 'IN_PROGRESS', 'WAITING')) AS has_pending_plan
FROM assets a
JOIN asset_categories c ON c.category_id = a.category_id
LEFT JOIN purchases p   ON p.purchase_id = a.purchase_id
LEFT JOIN last_done ld  ON ld.asset_id = a.asset_id
WHERE a.status <> 'RETIRED'
  AND c.maintenance_interval_days IS NOT NULL;

-- ---------------------------------------------------------------------
-- v_it_staff_workload: IT personeli iş yükü (GROUP BY + FILTER)
-- Talep atamada "en az yüklü personel" kararı için.
-- ---------------------------------------------------------------------
CREATE VIEW v_it_staff_workload AS
SELECT e.employee_id,
       e.first_name || ' ' || e.last_name                               AS staff_name,
       COUNT(t.ticket_id) FILTER (WHERE t.status IN ('IN_PROGRESS', 'WAITING')) AS active_tickets,
       COUNT(t.ticket_id) FILTER (WHERE t.status IN ('IN_PROGRESS', 'WAITING')
                                   AND t.priority IN ('HIGH', 'CRITICAL'))      AS high_priority_tickets,
       (SELECT COUNT(*) FROM maintenance_records m
         WHERE m.assigned_to_id = e.employee_id
           AND m.status IN ('IN_PROGRESS', 'WAITING'))                  AS open_maintenance
FROM employees e
JOIN users u ON u.employee_id = e.employee_id
             AND u.role = 'IT_STAFF' AND u.account_status = 'ACTIVE'
LEFT JOIN support_tickets t ON t.assigned_to_id = e.employee_id
WHERE e.is_active
GROUP BY e.employee_id, e.first_name, e.last_name;

-- ---------------------------------------------------------------------
-- v_repeated_faults: son 180 günde 2 veya daha fazla arıza kaydı olan cihazlar (GROUP BY + HAVING)
-- Kullanım: "bu cihazı değiştirmeli miyiz?" kararı.
-- ---------------------------------------------------------------------
CREATE VIEW v_repeated_faults AS
SELECT a.asset_id,
       a.asset_tag,
       a.brand,
       a.model,
       COUNT(f.fault_id)    AS fault_count,
       MAX(f.reported_at)   AS last_fault_at
FROM fault_records f
JOIN assets a ON a.asset_id = f.asset_id
WHERE f.reported_at >= now() - INTERVAL '180 days'
GROUP BY a.asset_id, a.asset_tag, a.brand, a.model
HAVING COUNT(f.fault_id) >= 2;
