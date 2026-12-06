-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 05_triggers.sql
-- Trigger fonksiyonları ve trigger'lar. Amaç: tablolar arası tutarlılığı veritabanının KENDİSİNİN
-- garanti etmesi (backend hata yapsa, pgAdmin'den elle SQL çalıştırılsa bile).
-- NOT (zamanlama): v3 kararında trigger'lar Aşama 6'daydı; "vize = veritabanı tamam" kararıyla
-- bu aşamaya alındı (bkz. docs/VERITABANI_TASARIMI.md).
-- Trigger adlarındaki 01_, 02_ ... ön ekleri aynı olay için çalışma sırasını belirler
-- (PostgreSQL aynı olaydaki trigger'ları ada göre alfabetik sırayla çalıştırır).
-- =====================================================================


-- #####################################################################
-- A. GENEL YARDIMCILAR
-- #####################################################################

-- updated_at DEFAULT now() yalnızca INSERT'te çalışır; UPDATE'te kendiliğinden değişmez.
-- Backend updated_at'i açıkça değiştirdiyse (ör. geçmiş tarihli veri) dokunmaz.
CREATE FUNCTION fn_set_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.updated_at IS NOT DISTINCT FROM OLD.updated_at THEN
        NEW.updated_at := now();
    END IF;
    RETURN NEW;
END $$;

-- Salt-ekleme (append-only) tabloları: UPDATE / DELETE / TRUNCATE herkese kapalı (sahip dahil).
CREATE FUNCTION fn_block_modification() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% tablosu salt-ekleme (append-only) tablosudur; % işlemi yasak', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'restrict_violation';
END $$;

-- Silme yerine pasife alma / emekliye ayırma kuralı: kayıtlar fiziksel olarak silinemez.
CREATE FUNCTION fn_block_delete() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% tablosundan kayıt silinemez; pasife alın / emekliye ayırın / durumunu değiştirin', TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END $$;

-- Atanan kişi aktif bir IT_STAFF kullanıcısı mı? (support_tickets.assigned_to_id,
-- maintenance_records.assigned_to_id). Tablolar arası kural olduğu için CHECK ile yazılamaz.
CREATE FUNCTION fn_assert_it_staff(p_employee_id INTEGER) RETURNS VOID LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM users u JOIN employees e ON e.employee_id = u.employee_id
                    WHERE u.employee_id = p_employee_id AND u.role = 'IT_STAFF'
                      AND u.account_status = 'ACTIVE' AND e.is_active) THEN
        RAISE EXCEPTION 'Çalışan % aktif bir IT_STAFF kullanıcısı değil; atama yapılamaz', p_employee_id
            USING ERRCODE = 'check_violation';
    END IF;
END $$;

-- updated_at trigger'ları
CREATE TRIGGER trg_employees_01_updated_at   BEFORE UPDATE ON employees
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_users_01_updated_at       BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_assets_01_updated_at      BEFORE UPDATE ON assets
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_tickets_01_updated_at     BEFORE UPDATE ON support_tickets
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_faults_01_updated_at      BEFORE UPDATE ON fault_records
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_maintenance_01_updated_at BEFORE UPDATE ON maintenance_records
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();

-- Geçmiş / denetim tabloları değiştirilemez
CREATE TRIGGER trg_ticket_history_immutable BEFORE UPDATE OR DELETE ON ticket_status_history
    FOR EACH ROW EXECUTE FUNCTION fn_block_modification();
CREATE TRIGGER trg_ticket_history_no_truncate BEFORE TRUNCATE ON ticket_status_history
    FOR EACH STATEMENT EXECUTE FUNCTION fn_block_modification();
CREATE TRIGGER trg_maint_history_immutable BEFORE UPDATE OR DELETE ON maintenance_status_history
    FOR EACH ROW EXECUTE FUNCTION fn_block_modification();
CREATE TRIGGER trg_maint_history_no_truncate BEFORE TRUNCATE ON maintenance_status_history
    FOR EACH STATEMENT EXECUTE FUNCTION fn_block_modification();
CREATE TRIGGER trg_audit_logs_immutable BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION fn_block_modification();
CREATE TRIGGER trg_audit_logs_no_truncate BEFORE TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION fn_block_modification();

-- Silinemeyen ana kayıtlar (silme yerine durum değiştirilir)
CREATE TRIGGER trg_assets_no_delete       BEFORE DELETE ON assets
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_employees_no_delete    BEFORE DELETE ON employees
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_users_no_delete        BEFORE DELETE ON users
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_assignments_no_delete  BEFORE DELETE ON assignments
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_tickets_no_delete      BEFORE DELETE ON support_tickets
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_faults_no_delete       BEFORE DELETE ON fault_records
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_maintenance_no_delete  BEFORE DELETE ON maintenance_records
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_warranty_service_no_delete BEFORE DELETE ON warranty_service_records
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();
CREATE TRIGGER trg_location_no_delete     BEFORE DELETE ON asset_location_history
    FOR EACH ROW EXECUTE FUNCTION fn_block_delete();


-- #####################################################################
-- B. CİHAZ DURUMU TUTARLILIĞI (assets.status)
-- Değişmezler (invariant):
--   I1  RETIRED      => aktif zimmet yok VE açık bakım yok
--   I2  IN_MAINTENANCE <=> açık bakım (IN_PROGRESS/WAITING) var
--   I3  ASSIGNED     => aktif zimmet var
--   I4  AVAILABLE    => aktif zimmet yok
--   I5  ortak cihaz (department_id dolu) => aktif zimmet yok
-- Bu kurallar ERTELENMİŞ (DEFERRABLE INITIALLY DEFERRED) constraint trigger ile COMMIT anında
-- denetlenir: zimmet + durum güncellemesi aynı transaction'da ara adımlarda geçici tutarsız
-- olabilir; kural, transaction sonunda geçerli olmak zorundadır.
-- #####################################################################

CREATE FUNCTION fn_check_asset_consistency(p_asset_id INTEGER) RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    v_status   VARCHAR(20);
    v_dept     INTEGER;
    v_assigned BOOLEAN;
    v_open     BOOLEAN;
BEGIN
    SELECT status, department_id INTO v_status, v_dept FROM assets WHERE asset_id = p_asset_id;
    IF NOT FOUND THEN RETURN; END IF;

    v_assigned := EXISTS (SELECT 1 FROM assignments
                           WHERE asset_id = p_asset_id AND returned_at IS NULL);
    v_open     := EXISTS (SELECT 1 FROM maintenance_records
                           WHERE asset_id = p_asset_id AND status IN ('IN_PROGRESS', 'WAITING'));

    IF v_status = 'RETIRED' AND (v_assigned OR v_open) THEN
        RAISE EXCEPTION 'Cihaz % tutarlılık ihlali: RETIRED cihazın aktif zimmeti veya açık bakımı olamaz', p_asset_id
            USING ERRCODE = 'check_violation';
    END IF;
    IF (v_status = 'IN_MAINTENANCE') <> v_open THEN
        RAISE EXCEPTION 'Cihaz % tutarlılık ihlali: IN_MAINTENANCE durumu ancak ve ancak açık bakım varken geçerlidir (durum=%, açık bakım=%)',
            p_asset_id, v_status, v_open USING ERRCODE = 'check_violation';
    END IF;
    IF v_status = 'ASSIGNED' AND NOT v_assigned THEN
        RAISE EXCEPTION 'Cihaz % tutarlılık ihlali: ASSIGNED cihazın aktif zimmeti yok', p_asset_id
            USING ERRCODE = 'check_violation';
    END IF;
    IF v_status = 'AVAILABLE' AND v_assigned THEN
        RAISE EXCEPTION 'Cihaz % tutarlılık ihlali: aktif zimmeti olan cihaz AVAILABLE olamaz', p_asset_id
            USING ERRCODE = 'check_violation';
    END IF;
    IF v_dept IS NOT NULL AND v_assigned THEN
        RAISE EXCEPTION 'Cihaz % tutarlılık ihlali: ortak kullanım (departmanlı) cihaz zimmetlenemez', p_asset_id
            USING ERRCODE = 'check_violation';
    END IF;
END $$;

CREATE FUNCTION fn_ctrg_asset_consistency() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM fn_check_asset_consistency(NEW.asset_id);
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER ctrg_assets_consistency
    AFTER INSERT OR UPDATE ON assets
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION fn_ctrg_asset_consistency();
CREATE CONSTRAINT TRIGGER ctrg_assignments_consistency
    AFTER INSERT OR UPDATE ON assignments
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION fn_ctrg_asset_consistency();
CREATE CONSTRAINT TRIGGER ctrg_maintenance_consistency
    AFTER INSERT OR UPDATE ON maintenance_records
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION fn_ctrg_asset_consistency();

-- RETIRED sonlu durumdur (emekli cihaz geri alınmaz; yanlışlıkla emekli edilen kayıt için DBA müdahalesi gerekir)
CREATE FUNCTION fn_assets_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'RETIRED' AND NEW.status <> 'RETIRED' THEN
        RAISE EXCEPTION 'Cihaz % emekliye ayrılmış (RETIRED); durumu değiştirilemez', OLD.asset_id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_assets_02_guard BEFORE UPDATE ON assets
    FOR EACH ROW EXECUTE FUNCTION fn_assets_guard();


-- #####################################################################
-- C. ZİMMET / İADE
-- #####################################################################

-- Yeni zimmet: cihaz AVAILABLE olmalı (bakımdaki / arızalı / emekli / zaten zimmetli cihaz verilemez),
-- ortak cihaz olmamalı, çalışan aktif olmalı. Cihaz satırı FOR UPDATE ile kilitlenir:
-- aynı cihaza iki eşzamanlı zimmet isteğinden ikincisi bekler, ilk COMMIT'ten sonra ASSIGNED görür ve reddedilir.
CREATE FUNCTION fn_assignments_before_insert() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_status VARCHAR(20); v_dept INTEGER; v_active BOOLEAN;
BEGIN
    IF NEW.returned_at IS NOT NULL THEN
        RAISE EXCEPTION 'Zimmet kaydı aktif olarak açılmalıdır; iade ayrı bir güncellemedir'
            USING ERRCODE = 'check_violation';
    END IF;
    SELECT status, department_id INTO v_status, v_dept
      FROM assets WHERE asset_id = NEW.asset_id FOR UPDATE;
    IF NOT FOUND THEN RETURN NEW; END IF;        -- FK hatası kendi mesajıyla oluşur
    IF v_status <> 'AVAILABLE' THEN
        RAISE EXCEPTION 'Cihaz % zimmetlenemez: durumu % (yalnızca AVAILABLE zimmetlenebilir)', NEW.asset_id, v_status
            USING ERRCODE = 'check_violation';
    END IF;
    IF v_dept IS NOT NULL THEN
        RAISE EXCEPTION 'Cihaz % ortak kullanım cihazıdır; kişiye zimmetlenemez', NEW.asset_id
            USING ERRCODE = 'check_violation';
    END IF;
    SELECT is_active INTO v_active FROM employees WHERE employee_id = NEW.employee_id;
    IF v_active IS NOT TRUE THEN
        RAISE EXCEPTION 'Pasif çalışana (%) zimmet yapılamaz', NEW.employee_id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_assignments_01_before_insert BEFORE INSERT ON assignments
    FOR EACH ROW EXECUTE FUNCTION fn_assignments_before_insert();

-- Zimmet sonrası: cihaz ASSIGNED olur, fiziksel durum teslim durumuna eşitlenir, çalışana bildirim.
CREATE FUNCTION fn_assignments_after_insert() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_tag VARCHAR(30); v_user INTEGER;
BEGIN
    UPDATE assets SET status = 'ASSIGNED', physical_condition = NEW.delivery_condition
     WHERE asset_id = NEW.asset_id RETURNING asset_tag INTO v_tag;

    SELECT user_id INTO v_user FROM users
     WHERE employee_id = NEW.employee_id AND account_status = 'ACTIVE';
    IF v_user IS NOT NULL THEN
        INSERT INTO notifications (recipient_id, notification_type, severity, title, message, asset_id, dedup_key)
        VALUES (v_user, 'ASSET_ASSIGNED', 'INFO', 'Size cihaz zimmetlendi: ' || v_tag,
                v_tag || ' etiketli cihaz adınıza zimmetlendi.', NEW.asset_id,
                'ASSET_ASSIGNED:' || NEW.assignment_id)
        ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_assignments_02_after_insert AFTER INSERT ON assignments
    FOR EACH ROW EXECUTE FUNCTION fn_assignments_after_insert();

-- Zimmet kaydının kimlik alanları değişmez; iade edilmiş kayıt dondurulur (geçmiş korunur).
CREATE FUNCTION fn_assignments_guard_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.returned_at IS NOT NULL THEN
        RAISE EXCEPTION 'İade edilmiş zimmet kaydı (%) değiştirilemez', OLD.assignment_id
            USING ERRCODE = 'restrict_violation';
    END IF;
    IF (NEW.asset_id, NEW.employee_id, NEW.assigned_by_id, NEW.assigned_at)
       IS DISTINCT FROM (OLD.asset_id, OLD.employee_id, OLD.assigned_by_id, OLD.assigned_at) THEN
        RAISE EXCEPTION 'Zimmet kaydında cihaz, çalışan, veren kişi ve zimmet zamanı değiştirilemez'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_assignments_03_guard_update BEFORE UPDATE ON assignments
    FOR EACH ROW EXECUTE FUNCTION fn_assignments_guard_update();

-- İade sonrası cihaz durumu (kesinleşmiş kural): ASSIGNED -> AVAILABLE. Hasarlı iade de AVAILABLE'dır;
-- hasar physical_condition = DAMAGED ve damage_description ile kaydedilir, FAULTY'ye geçiş
-- yetkili kişinin ayrıca yaptığı bir güncellemedir. Açık bakımdaki (IN_MAINTENANCE) ve zaten FAULTY
-- olan cihazın durumu korunur.
CREATE FUNCTION fn_assignments_after_return() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE assets
       SET physical_condition = NEW.return_condition,
           status = CASE WHEN status = 'ASSIGNED' THEN 'AVAILABLE' ELSE status END
     WHERE asset_id = NEW.asset_id;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_assignments_04_after_return
    AFTER UPDATE ON assignments
    FOR EACH ROW WHEN (OLD.returned_at IS NULL AND NEW.returned_at IS NOT NULL)
    EXECUTE FUNCTION fn_assignments_after_return();


-- #####################################################################
-- D. BAKIM
-- #####################################################################

CREATE FUNCTION fn_maintenance_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_asset_status VARCHAR(20);
BEGIN
    IF NEW.assigned_to_id IS NOT NULL
       AND (TG_OP = 'INSERT' OR NEW.assigned_to_id IS DISTINCT FROM OLD.assigned_to_id) THEN
        PERFORM fn_assert_it_staff(NEW.assigned_to_id);
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF NEW.asset_id <> OLD.asset_id THEN
            RAISE EXCEPTION 'Bakım kaydının cihazı değiştirilemez' USING ERRCODE = 'restrict_violation';
        END IF;
        IF OLD.status IN ('COMPLETED', 'CANCELLED') THEN
            RAISE EXCEPTION 'Kapanmış bakım kaydı (%) değiştirilemez', OLD.maintenance_id
                USING ERRCODE = 'restrict_violation';
        END IF;
        IF NEW.status <> OLD.status AND NOT (
               (OLD.status = 'PLANNED'     AND NEW.status IN ('IN_PROGRESS', 'CANCELLED'))
            OR (OLD.status = 'IN_PROGRESS' AND NEW.status IN ('WAITING', 'COMPLETED', 'CANCELLED'))
            OR (OLD.status = 'WAITING'     AND NEW.status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'))) THEN
            RAISE EXCEPTION 'Geçersiz bakım durum geçişi: % -> %', OLD.status, NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;

    -- Bakım açılıyorsa cihaz emekli olamaz
    IF NEW.status IN ('IN_PROGRESS', 'WAITING')
       AND (TG_OP = 'INSERT' OR OLD.status = 'PLANNED') THEN
        SELECT status INTO v_asset_status FROM assets WHERE asset_id = NEW.asset_id;
        IF v_asset_status = 'RETIRED' THEN
            RAISE EXCEPTION 'Emekli (RETIRED) cihaz için bakım başlatılamaz: %', NEW.asset_id
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;

    -- Kolaylık: tarih verilmediyse bugünü yaz
    IF NEW.status IN ('IN_PROGRESS', 'WAITING') AND NEW.started_date IS NULL THEN
        NEW.started_date := CURRENT_DATE;
    END IF;
    IF NEW.status = 'COMPLETED' AND NEW.completed_date IS NULL THEN
        NEW.completed_date := CURRENT_DATE;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_maintenance_02_guard BEFORE INSERT OR UPDATE ON maintenance_records
    FOR EACH ROW EXECUTE FUNCTION fn_maintenance_guard();

-- Bakım açılınca cihaz IN_MAINTENANCE; kapanınca aktif zimmet varsa ASSIGNED, yoksa AVAILABLE.
CREATE FUNCTION fn_maintenance_sync_asset() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_open_new BOOLEAN; v_open_old BOOLEAN;
BEGIN
    v_open_new := NEW.status IN ('IN_PROGRESS', 'WAITING');
    v_open_old := TG_OP = 'UPDATE' AND OLD.status IN ('IN_PROGRESS', 'WAITING');

    IF v_open_new AND NOT v_open_old THEN
        UPDATE assets SET status = 'IN_MAINTENANCE'
         WHERE asset_id = NEW.asset_id AND status <> 'RETIRED';
    ELSIF v_open_old AND NOT v_open_new THEN
        UPDATE assets
           SET status = CASE WHEN EXISTS (SELECT 1 FROM assignments
                                           WHERE asset_id = NEW.asset_id AND returned_at IS NULL)
                             THEN 'ASSIGNED' ELSE 'AVAILABLE' END
         WHERE asset_id = NEW.asset_id AND status = 'IN_MAINTENANCE';
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_maintenance_03_sync_asset AFTER INSERT OR UPDATE ON maintenance_records
    FOR EACH ROW EXECUTE FUNCTION fn_maintenance_sync_asset();

CREATE FUNCTION fn_maintenance_history() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' OR NEW.status IS DISTINCT FROM OLD.status THEN
        INSERT INTO maintenance_status_history (maintenance_id, old_status, new_status, changed_by_id, changed_at)
        VALUES (NEW.maintenance_id,
                CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE OLD.status END,
                NEW.status, NEW.updated_by_id,
                CASE WHEN TG_OP = 'INSERT' THEN NEW.created_at ELSE NEW.updated_at END);
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_maintenance_04_history AFTER INSERT OR UPDATE ON maintenance_records
    FOR EACH ROW EXECUTE FUNCTION fn_maintenance_history();


-- #####################################################################
-- E. DESTEK TALEPLERİ
-- #####################################################################

CREATE FUNCTION fn_tickets_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_active BOOLEAN;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'OPEN' THEN
            RAISE EXCEPTION 'Yeni destek talebi OPEN durumunda açılmalıdır (verilen: %)', NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
        SELECT is_active INTO v_active FROM employees WHERE employee_id = NEW.requester_id;
        IF v_active IS NOT TRUE THEN
            RAISE EXCEPTION 'Pasif çalışan (%) destek talebi açamaz', NEW.requester_id
                USING ERRCODE = 'check_violation';
        END IF;
    ELSE
        IF NEW.requester_id <> OLD.requester_id OR NEW.created_at <> OLD.created_at THEN
            RAISE EXCEPTION 'Talebi açan kişi ve açılış zamanı değiştirilemez'
                USING ERRCODE = 'restrict_violation';
        END IF;
        IF OLD.status = 'CLOSED' THEN
            RAISE EXCEPTION 'Kapatılmış talep (%) değiştirilemez; talepler yeniden açılmaz', OLD.ticket_id
                USING ERRCODE = 'restrict_violation';
        END IF;
        IF NEW.status <> OLD.status AND NOT (
               (OLD.status = 'OPEN'        AND NEW.status IN ('IN_PROGRESS', 'CLOSED'))
            OR (OLD.status = 'IN_PROGRESS' AND NEW.status IN ('WAITING', 'RESOLVED', 'CLOSED'))
            OR (OLD.status = 'WAITING'     AND NEW.status IN ('IN_PROGRESS', 'CLOSED'))
            OR (OLD.status = 'RESOLVED'    AND NEW.status = 'CLOSED')) THEN
            RAISE EXCEPTION 'Geçersiz talep durum geçişi: % -> %', OLD.status, NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
        -- çözülme/kapanma anı: updated_at (01_updated_at trigger'ı bundan önce çalışır)
        IF NEW.status IN ('RESOLVED', 'CLOSED') AND NEW.resolved_at IS NULL THEN
            NEW.resolved_at := NEW.updated_at;
        END IF;
    END IF;

    IF NEW.assigned_to_id IS NOT NULL
       AND (TG_OP = 'INSERT' OR NEW.assigned_to_id IS DISTINCT FROM OLD.assigned_to_id) THEN
        PERFORM fn_assert_it_staff(NEW.assigned_to_id);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_tickets_02_guard BEFORE INSERT OR UPDATE ON support_tickets
    FOR EACH ROW EXECUTE FUNCTION fn_tickets_guard();

-- Durum geçmişi talep ile AYNI transaction'da otomatik yazılır (açılış: NULL -> OPEN dahil).
CREATE FUNCTION fn_tickets_history() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' OR NEW.status IS DISTINCT FROM OLD.status THEN
        INSERT INTO ticket_status_history (ticket_id, old_status, new_status, changed_by_id, changed_at)
        VALUES (NEW.ticket_id,
                CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE OLD.status END,
                NEW.status, NEW.updated_by_id,
                CASE WHEN TG_OP = 'INSERT' THEN NEW.created_at ELSE NEW.updated_at END);
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_tickets_03_history AFTER INSERT OR UPDATE ON support_tickets
    FOR EACH ROW EXECUTE FUNCTION fn_tickets_history();

-- Bildirim: talep birine atanınca atanan kişiye; durum değişince talebi açana (kendisi değiştirmediyse).
CREATE FUNCTION fn_tickets_notify() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_user INTEGER; v_stamp TEXT;
BEGIN
    v_stamp := to_char(CASE WHEN TG_OP = 'INSERT' THEN NEW.created_at ELSE NEW.updated_at END,
                       'YYYYMMDDHH24MISSUS');
    IF NEW.assigned_to_id IS NOT NULL
       AND (TG_OP = 'INSERT' OR NEW.assigned_to_id IS DISTINCT FROM OLD.assigned_to_id) THEN
        SELECT user_id INTO v_user FROM users
         WHERE employee_id = NEW.assigned_to_id AND account_status = 'ACTIVE';
        IF v_user IS NOT NULL THEN
            INSERT INTO notifications (recipient_id, notification_type, severity, title, message, ticket_id, dedup_key)
            VALUES (v_user, 'TICKET_ASSIGNED',
                    CASE WHEN NEW.priority IN ('HIGH', 'CRITICAL') THEN 'WARNING' ELSE 'INFO' END,
                    'Size talep atandı: #' || NEW.ticket_id, NEW.title, NEW.ticket_id,
                    'TICKET_ASSIGNED:' || NEW.ticket_id || ':' || v_stamp)
            ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
        END IF;
    END IF;

    IF TG_OP = 'UPDATE' AND NEW.status IS DISTINCT FROM OLD.status
       AND NEW.requester_id <> NEW.updated_by_id THEN
        SELECT user_id INTO v_user FROM users
         WHERE employee_id = NEW.requester_id AND account_status = 'ACTIVE';
        IF v_user IS NOT NULL THEN
            INSERT INTO notifications (recipient_id, notification_type, severity, title, message, ticket_id, dedup_key)
            VALUES (v_user, 'TICKET_STATUS_CHANGED', 'INFO',
                    'Talebiniz güncellendi: #' || NEW.ticket_id,
                    'Talep durumu: ' || OLD.status || ' -> ' || NEW.status, NEW.ticket_id,
                    'TICKET_STATUS:' || NEW.ticket_id || ':' || NEW.status || ':' || v_stamp)
            ON CONFLICT (recipient_id, dedup_key) DO NOTHING;
        END IF;
    END IF;
    RETURN NULL;
END $$;
CREATE TRIGGER trg_tickets_04_notify AFTER INSERT OR UPDATE ON support_tickets
    FOR EACH ROW EXECUTE FUNCTION fn_tickets_notify();


-- #####################################################################
-- F. KULLANICI / ÇALIŞAN
-- #####################################################################

-- Çalışan pasife alınırken: aktif zimmeti varsa engellenir (önce iade alınmalı);
-- bağlı kullanıcı hesabı otomatik DISABLED olur. Yeniden aktifleştirme hesabı otomatik açmaz (Admin onayı gerekir).
CREATE FUNCTION fn_employees_deactivate() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM assignments WHERE employee_id = NEW.employee_id AND returned_at IS NULL) THEN
        RAISE EXCEPTION 'Çalışan % pasife alınamaz: iade edilmemiş zimmetli cihazı var', NEW.employee_id
            USING ERRCODE = 'check_violation';
    END IF;
    UPDATE users SET account_status = 'DISABLED'
     WHERE employee_id = NEW.employee_id AND account_status <> 'DISABLED';
    RETURN NEW;
END $$;
CREATE TRIGGER trg_employees_02_deactivate
    BEFORE UPDATE ON employees
    FOR EACH ROW WHEN (OLD.is_active AND NOT NEW.is_active)
    EXECUTE FUNCTION fn_employees_deactivate();

-- Hesap kuralları: ACTIVE hesap aktif çalışana ait olmalı; PENDING -> ACTIVE geçişinde
-- onaylayan aktif bir ADMIN olmalı (kendi hesabını onaylayamaz).
CREATE FUNCTION fn_users_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.account_status = 'ACTIVE'
       AND NOT EXISTS (SELECT 1 FROM employees WHERE employee_id = NEW.employee_id AND is_active) THEN
        RAISE EXCEPTION 'Pasif çalışanın hesabı ACTIVE yapılamaz (employee_id=%)', NEW.employee_id
            USING ERRCODE = 'check_violation';
    END IF;
    IF TG_OP = 'UPDATE' AND OLD.account_status = 'PENDING' AND NEW.account_status = 'ACTIVE' THEN
        IF NEW.approved_by_id IS NULL
           OR NEW.approved_by_id = NEW.user_id
           OR NOT EXISTS (SELECT 1 FROM users WHERE user_id = NEW.approved_by_id
                             AND role = 'ADMIN' AND account_status = 'ACTIVE') THEN
            RAISE EXCEPTION 'Hesap onayı için başka bir aktif ADMIN kullanıcı (approved_by_id) gerekir'
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_users_02_guard BEFORE INSERT OR UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION fn_users_guard();


-- #####################################################################
-- G. KONUM GEÇMİŞİ ve GARANTİ SERVİSİ
-- #####################################################################

-- Yeni konum eklenince cihazın açık (valid_to IS NULL) önceki konumu otomatik kapanır.
CREATE FUNCTION fn_location_close_previous() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE asset_location_history SET valid_to = NEW.valid_from
     WHERE asset_id = NEW.asset_id AND valid_to IS NULL;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_location_01_close_previous BEFORE INSERT ON asset_location_history
    FOR EACH ROW EXECUTE FUNCTION fn_location_close_previous();

-- Konum satırında yalnızca valid_to (NULL -> değer) değişebilir; geçmiş yeniden yazılamaz.
CREATE FUNCTION fn_location_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.valid_to IS NOT NULL
       OR (NEW.asset_id, NEW.building, NEW.floor, NEW.room, NEW.valid_from, NEW.changed_by_id, NEW.note)
          IS DISTINCT FROM (OLD.asset_id, OLD.building, OLD.floor, OLD.room, OLD.valid_from, OLD.changed_by_id, OLD.note) THEN
        RAISE EXCEPTION 'Konum geçmişi değiştirilemez (yalnızca açık kaydın bitişi kapatılabilir)'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_location_02_guard BEFORE UPDATE ON asset_location_history
    FOR EACH ROW EXECUTE FUNCTION fn_location_guard();

-- Garanti kapsamında işaretlenen servis kaydı, gönderim tarihinde garanti süresi içinde olmalı.
CREATE FUNCTION fn_warranty_service_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_start DATE; v_end DATE;
BEGIN
    IF NEW.covered_by_warranty THEN
        SELECT warranty_start_date, warranty_end_date INTO v_start, v_end
          FROM assets WHERE asset_id = NEW.asset_id;
        IF v_start IS NULL OR NEW.sent_date NOT BETWEEN v_start AND v_end THEN
            RAISE EXCEPTION 'Cihaz % için garanti kapsamı iddia edildi ama % tarihi garanti süresi dışında (% - %)',
                NEW.asset_id, NEW.sent_date, v_start, v_end USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_warranty_service_01_guard BEFORE INSERT OR UPDATE ON warranty_service_records
    FOR EACH ROW EXECUTE FUNCTION fn_warranty_service_guard();


-- ---------------------------------------------------------------------
-- Audit log yetkilendirme notu (uygulama DB rolü oluşturulurken, final aşaması):
--   REVOKE ALL ON audit_logs FROM PUBLIC;
--   GRANT INSERT, SELECT ON audit_logs TO itops_app;   -- UPDATE/DELETE hiç verilmez
-- Trigger, tablo sahibi dahil herkese UPDATE/DELETE/TRUNCATE'i zaten kapatır.
-- ---------------------------------------------------------------------
