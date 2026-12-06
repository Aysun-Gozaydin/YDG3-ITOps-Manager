-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 02_indexes.sql
-- Yalnızca VERİ BÜTÜNLÜĞÜ için gereken 3 partial unique index.
-- Performans indexleri BİLİNÇLİ OLARAK yoktur (aşağıdaki not).
-- =====================================================================

-- Aynı cihaz aynı anda yalnızca BİR kişiye aktif olarak zimmetlenebilir.
-- Yalnızca returned_at IS NULL satırlar kontrol edilir; iade edilmiş geçmiş satırlar sınırsızdır.
CREATE UNIQUE INDEX uq_assignments_active_asset
    ON assignments (asset_id)
    WHERE returned_at IS NULL;

-- Bir cihazda aynı anda yalnızca BİR açık bakım (IN_PROGRESS veya WAITING) olabilir.
-- PLANNED / COMPLETED / CANCELLED kayıtlar sınırsızdır. Hem INSERT hem de durum güncellemesinde çakışmayı yakalar.
CREATE UNIQUE INDEX uq_maintenance_open_asset
    ON maintenance_records (asset_id)
    WHERE status IN ('IN_PROGRESS', 'WAITING');

-- Bir cihazın aynı anda yalnızca BİR güncel konumu olabilir (valid_to IS NULL).
CREATE UNIQUE INDEX uq_location_current_asset
    ON asset_location_history (asset_id)
    WHERE valid_to IS NULL;

-- ---------------------------------------------------------------------
-- BİLİNÇLİ OLARAK EKLENMEYENLER (karar: performans indexleri EXPLAIN ANALYZE ile kanıtlanınca eklenecek).
-- PostgreSQL FK sütunlarına otomatik index oluşturmaz. Aday indexler (ölçüm sonrası karar):
--   assignments(employee_id)            "çalışanın zimmetleri"
--   support_tickets(requester_id), (assigned_to_id), (status)
--   ticket_status_history(ticket_id), ticket_comments(ticket_id)
--   maintenance_records(asset_id, status), (scheduled_date) WHERE status = 'PLANNED'
--   notifications(recipient_id) WHERE is_read = false
--   assets(category_id), (status), assets(warranty_end_date)
--   audit_logs(entity_type, entity_id), (created_at)
-- ---------------------------------------------------------------------
