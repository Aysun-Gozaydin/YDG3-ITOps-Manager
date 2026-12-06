-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 04_functions.sql
-- Backend'in doğrudan çağırabileceği saklı fonksiyonlar (Stored Function).
-- Trigger fonksiyonları 05_triggers.sql içindedir.
-- plpgsql gövdeleri çağrı anında çözüldüğü için bu dosya trigger'lardan önce yüklenebilir.
-- =====================================================================

-- ---------------------------------------------------------------------
-- fn_asset_total_maintenance_cost: bir cihazın toplam bakım/onarım maliyeti
-- = tamamlanmış ve garanti DIŞI bakım maliyetleri + garanti DIŞI (ücretli) servis maliyetleri.
-- Senaryo: "Bu cihaza ne kadar harcadık? Yenisini almak daha mı ucuz?"
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_asset_total_maintenance_cost(p_asset_id INTEGER)
RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT COALESCE((SELECT SUM(cost) FROM maintenance_records
                      WHERE asset_id = p_asset_id AND status = 'COMPLETED'
                        AND covered_by_warranty = false), 0)
         + COALESCE((SELECT SUM(cost) FROM warranty_service_records
                      WHERE asset_id = p_asset_id AND covered_by_warranty = false), 0);
$$;

-- ---------------------------------------------------------------------
-- fn_ticket_resolution_time: talebin çözülme süresi (resolved_at - created_at).
-- Çözülmemiş talep için NULL. Senaryo: ortalama çözüm süresi raporu.
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_ticket_resolution_time(p_ticket_id INTEGER)
RETURNS INTERVAL
LANGUAGE sql STABLE AS $$
    SELECT resolved_at - created_at FROM support_tickets WHERE ticket_id = p_ticket_id;
$$;

-- ---------------------------------------------------------------------
-- fn_assign_asset: cihazı çalışana zimmetler. Tüm kurallar (cihaz AVAILABLE mi, ortak cihaz mı,
-- çalışan aktif mi, tek aktif zimmet) trigger/index tarafından zorlanır; durum otomatik ASSIGNED olur.
-- Fonksiyon tek bir ifade olduğundan tek transaction içinde atomik çalışır.
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_assign_asset(
    p_asset_id INTEGER, p_employee_id INTEGER, p_assigned_by_id INTEGER,
    p_condition VARCHAR DEFAULT 'GOOD', p_notes VARCHAR DEFAULT NULL)
RETURNS INTEGER
LANGUAGE plpgsql AS $$
DECLARE v_id INTEGER;
BEGIN
    INSERT INTO assignments (asset_id, employee_id, assigned_by_id, delivery_condition, notes)
    VALUES (p_asset_id, p_employee_id, p_assigned_by_id, p_condition, p_notes)
    RETURNING assignment_id INTO v_id;
    RETURN v_id;
END $$;

-- ---------------------------------------------------------------------
-- fn_return_asset: aktif zimmeti kapatır (iade). Cihaz durumu trigger ile güncellenir:
-- iade -> AVAILABLE (açık bakım varsa IN_MAINTENANCE, zaten FAULTY ise FAULTY kalır).
-- Hasar, fiziksel durum (DAMAGED) ve açıklama ile kaydedilir; FAULTY'ye geçiş yetkili kişinin ayrı kararıdır.
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_return_asset(
    p_assignment_id INTEGER, p_returned_by_id INTEGER, p_return_type VARCHAR,
    p_return_condition VARCHAR, p_damage_description VARCHAR DEFAULT NULL)
RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE assignments
       SET returned_at = now(), returned_by_id = p_returned_by_id, return_type = p_return_type,
           return_condition = p_return_condition, damage_description = p_damage_description
     WHERE assignment_id = p_assignment_id AND returned_at IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Aktif zimmet bulunamadı: assignment_id=%', p_assignment_id;
    END IF;
END $$;

-- ---------------------------------------------------------------------
-- fn_transfer_asset: cihazı bir çalışandan diğerine devreder.
-- İKİ adım (iade + yeni zimmet) TEK transaction'da yapılır: ikincisi hata verirse
-- ilki de geri alınır; cihaz hiçbir zaman "zimmetsiz ama ASSIGNED" ara durumunda kalmaz.
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_transfer_asset(
    p_asset_id INTEGER, p_new_employee_id INTEGER, p_by_id INTEGER,
    p_condition VARCHAR DEFAULT 'GOOD', p_damage_description VARCHAR DEFAULT NULL)
RETURNS INTEGER
LANGUAGE plpgsql AS $$
DECLARE v_old INTEGER;
BEGIN
    SELECT assignment_id INTO v_old FROM assignments
     WHERE asset_id = p_asset_id AND returned_at IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Devredilecek aktif zimmet yok: asset_id=%', p_asset_id;
    END IF;
    PERFORM fn_return_asset(v_old, p_by_id, 'TRANSFER', p_condition, p_damage_description);
    RETURN fn_assign_asset(p_asset_id, p_new_employee_id, p_by_id, p_condition);
END $$;

-- ---------------------------------------------------------------------
-- fn_generate_due_notifications: zamana bağlı bildirimleri üretir; üretilen yeni bildirim sayısını döner.
--  * Garanti bitişi: 60 gün içinde WARNING, 30 gün içinde CRITICAL (her eşik için ayrı bildirim)
--  * Bakım: 7 gün içindeki PLANNED -> INFO; tarihi geçmiş PLANNED -> CRITICAL
-- Alıcılar: aktif ADMIN ve IT_STAFF kullanıcıları.
-- IDEMPOTENT: dedup_key + UNIQUE(recipient_id, dedup_key) + ON CONFLICT DO NOTHING sayesinde
-- günde 10 kez çalıştırılsa da aynı bildirim iki kez oluşmaz. Zamanlayıcı (cron/@Scheduled) final aşamasındadır.
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_generate_due_notifications(p_today DATE DEFAULT CURRENT_DATE)
RETURNS INTEGER
LANGUAGE plpgsql AS $$
DECLARE v_total INTEGER := 0; v_n INTEGER;
BEGIN
    INSERT INTO notifications (recipient_id, notification_type, severity, title, message, asset_id, dedup_key)
    SELECT u.user_id, 'WARRANTY_EXPIRING',
           CASE WHEN a.warranty_end_date - p_today <= 30 THEN 'CRITICAL' ELSE 'WARNING' END,
           'Garanti bitiyor: ' || a.asset_tag,
           a.brand || ' ' || a.model || ' garantisi ' || a.warranty_end_date || ' tarihinde bitiyor ('
               || (a.warranty_end_date - p_today) || ' gün kaldı).',
           a.asset_id,
           'WARRANTY:' || a.asset_id || ':' || a.warranty_end_date || ':'
               || CASE WHEN a.warranty_end_date - p_today <= 30 THEN '30' ELSE '60' END
    FROM assets a
    CROSS JOIN users u
    WHERE a.status <> 'RETIRED'
      AND a.warranty_end_date BETWEEN p_today AND p_today + 60
      AND u.role IN ('ADMIN', 'IT_STAFF') AND u.account_status = 'ACTIVE'
    ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
    GET DIAGNOSTICS v_n = ROW_COUNT; v_total := v_total + v_n;

    INSERT INTO notifications (recipient_id, notification_type, severity, title, message,
                               asset_id, maintenance_id, dedup_key)
    SELECT u.user_id, 'MAINTENANCE_UPCOMING', 'INFO',
           'Yaklaşan bakım: ' || a.asset_tag,
           a.asset_tag || ' için bakım ' || m.scheduled_date || ' tarihinde planlı.',
           a.asset_id, m.maintenance_id, 'MAINT_UPCOMING:' || m.maintenance_id
    FROM maintenance_records m
    JOIN assets a ON a.asset_id = m.asset_id
    CROSS JOIN users u
    WHERE m.status = 'PLANNED'
      AND m.scheduled_date BETWEEN p_today AND p_today + 7
      AND u.role IN ('ADMIN', 'IT_STAFF') AND u.account_status = 'ACTIVE'
    ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
    GET DIAGNOSTICS v_n = ROW_COUNT; v_total := v_total + v_n;

    INSERT INTO notifications (recipient_id, notification_type, severity, title, message,
                               asset_id, maintenance_id, dedup_key)
    SELECT u.user_id, 'MAINTENANCE_OVERDUE', 'CRITICAL',
           'Bakım gecikti: ' || a.asset_tag,
           a.asset_tag || ' için bakım ' || m.scheduled_date || ' tarihinde yapılmalıydı ('
               || (p_today - m.scheduled_date) || ' gün gecikme).',
           a.asset_id, m.maintenance_id, 'MAINT_OVERDUE:' || m.maintenance_id
    FROM maintenance_records m
    JOIN assets a ON a.asset_id = m.asset_id
    CROSS JOIN users u
    WHERE m.status = 'PLANNED'
      AND m.scheduled_date < p_today
      AND u.role IN ('ADMIN', 'IT_STAFF') AND u.account_status = 'ACTIVE'
    ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
    GET DIAGNOSTICS v_n = ROW_COUNT; v_total := v_total + v_n;

    RETURN v_total;
END $$;
