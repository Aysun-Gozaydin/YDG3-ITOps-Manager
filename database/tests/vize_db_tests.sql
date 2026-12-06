-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | tests/vize_db_tests.sql
-- Otomatik test seti. ÖN KOŞUL: 01..06 dosyaları yüklenmiş (örnek veriyle) bir veritabanı.
-- Çalıştırma:  psql -d <veritabani> -f database/tests/vize_db_tests.sql
-- Her test kendi alt-transaction'ında çalışır ve SONUNDA GERİ ALINIR; veritabanı değişmez
-- (bu da testin sonunda sayılarla doğrulanır). Ertelenmiş (deferred) constraint trigger'lar
-- SET CONSTRAINTS ALL IMMEDIATE ile test sonunda zorla çalıştırılır (= COMMIT anı simülasyonu).
-- Beklenti biçimi:  'OK'  -> hatasız çalışmalı (varsa assert sorgusu TRUE dönmeli)
--                   'ERR' -> herhangi bir hata,  'ERR:xxx' -> hata kısıt adında veya mesajında xxx geçmeli
-- =====================================================================
\set ON_ERROR_STOP on
\pset pager off

CREATE TEMP TABLE test_results (
    id SERIAL PRIMARY KEY, name TEXT, expect TEXT, outcome TEXT, passed BOOLEAN);

CREATE TEMP TABLE baseline AS
SELECT 'departments' t, count(*) n FROM departments UNION ALL SELECT 'employees', count(*) FROM employees
UNION ALL SELECT 'users', count(*) FROM users UNION ALL SELECT 'assets', count(*) FROM assets
UNION ALL SELECT 'assignments', count(*) FROM assignments UNION ALL SELECT 'tickets', count(*) FROM support_tickets
UNION ALL SELECT 'ticket_history', count(*) FROM ticket_status_history
UNION ALL SELECT 'maintenance', count(*) FROM maintenance_records
UNION ALL SELECT 'maint_history', count(*) FROM maintenance_status_history
UNION ALL SELECT 'notifications', count(*) FROM notifications UNION ALL SELECT 'audit', count(*) FROM audit_logs
UNION ALL SELECT 'locations', count(*) FROM asset_location_history UNION ALL SELECT 'faults', count(*) FROM fault_records;

CREATE FUNCTION pg_temp.e(p TEXT) RETURNS INT LANGUAGE sql AS $$ SELECT employee_id FROM employees WHERE email = p $$;
CREATE FUNCTION pg_temp.a(p TEXT) RETURNS INT LANGUAGE sql AS $$ SELECT asset_id FROM assets WHERE asset_tag = p $$;
CREATE FUNCTION pg_temp.u(p TEXT) RETURNS INT LANGUAGE sql AS
$$ SELECT u.user_id FROM users u JOIN employees e USING (employee_id) WHERE e.email = p $$;
CREATE FUNCTION pg_temp.tk(p TEXT) RETURNS INT LANGUAGE sql AS $$ SELECT ticket_id FROM support_tickets WHERE title = p $$;
CREATE FUNCTION pg_temp.h() RETURNS TEXT LANGUAGE sql AS
$$ SELECT '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy'::text $$;

CREATE FUNCTION pg_temp.t(p_name TEXT, p_sql TEXT, p_expect TEXT, p_assert TEXT DEFAULT NULL)
RETURNS VOID LANGUAGE plpgsql AS $f$
DECLARE v_msg TEXT := ''; v_con TEXT := ''; v_b BOOLEAN; v_outcome TEXT; v_pass BOOLEAN;
BEGIN
    BEGIN
        SET CONSTRAINTS ALL DEFERRED;
        EXECUTE p_sql;
        IF p_assert IS NOT NULL THEN
            EXECUTE p_assert INTO v_b;
            IF v_b IS NOT TRUE THEN RAISE EXCEPTION 'ASSERT_FAILED'; END IF;
        END IF;
        SET CONSTRAINTS ALL IMMEDIATE;
        RAISE EXCEPTION 'ROLLBACK_SENTINEL';
    EXCEPTION WHEN OTHERS THEN
        GET STACKED DIAGNOSTICS v_msg = MESSAGE_TEXT, v_con = CONSTRAINT_NAME;
    END;
    IF v_msg = 'ROLLBACK_SENTINEL' THEN
        v_outcome := 'OK';
        v_pass := (p_expect = 'OK');
    ELSE
        v_outcome := 'ERR: ' || left(v_msg, 160) || CASE WHEN v_con <> '' THEN ' [' || v_con || ']' ELSE '' END;
        v_pass := v_msg <> 'ASSERT_FAILED' AND p_expect LIKE 'ERR%'
                  AND (p_expect = 'ERR' OR position(substr(p_expect, 5) IN v_msg || ' ' || coalesce(v_con, '')) > 0);
    END IF;
    INSERT INTO test_results (name, expect, outcome, passed) VALUES (p_name, p_expect, v_outcome, v_pass);
END $f$;

\o /dev/null
-- ====================================================================== KATALOG / ŞEMA
SELECT pg_temp.t('[KATALOG] 22 tablo var', 'SELECT 1', 'OK', $q$SELECT count(*) = 22 FROM pg_tables WHERE schemaname = 'public'$q$);
SELECT pg_temp.t('[KATALOG] roles tablosu yok (rol = users.role)', 'SELECT 1', 'OK', $q$SELECT NOT EXISTS (SELECT 1 FROM pg_tables WHERE schemaname='public' AND tablename='roles')$q$);
SELECT pg_temp.t('[KATALOG] her tabloda PRIMARY KEY var', 'SELECT 1', 'OK',
  $q$SELECT NOT EXISTS (SELECT 1 FROM pg_tables t WHERE schemaname='public' AND NOT EXISTS
      (SELECT 1 FROM pg_constraint c WHERE c.conrelid = ('public.'||t.tablename)::regclass AND c.contype='p'))$q$);
SELECT pg_temp.t('[KATALOG] hiçbir FK CASCADE/SET NULL değil (hepsi RESTRICT)', 'SELECT 1', 'OK',
  $q$SELECT NOT EXISTS (SELECT 1 FROM pg_constraint WHERE contype='f' AND confdeltype <> 'r')$q$);
SELECT pg_temp.t('[KATALOG] 9 view var', 'SELECT 1', 'OK', $q$SELECT count(*) = 9 FROM pg_views WHERE schemaname='public'$q$);
SELECT pg_temp.t('[KATALOG] 3 partial unique index var', 'SELECT 1', 'OK',
  $q$SELECT count(*) = 3 FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_namespace n ON n.oid=c.relnamespace
      WHERE n.nspname='public' AND i.indisunique AND i.indpred IS NOT NULL$q$);
SELECT pg_temp.t('[KATALOG] her tabloda en az bir kısıt/FK ilişkisi tutarlı: spec tabloları assets''e bağlı', 'SELECT 1', 'OK',
  $q$SELECT count(*) = 4 FROM pg_constraint WHERE contype='f' AND conname IN
      ('fk_computer_specs_asset','fk_printer_specs_asset','fk_network_device_specs_asset','fk_monitor_specs_asset')$q$);

-- ====================================================================== DEPARTMENTS / EMPLOYEES
SELECT pg_temp.t('[DEP] aynı isimli departman', $q$INSERT INTO departments(name) VALUES ('Muhasebe')$q$, 'ERR:uq_departments_name');
SELECT pg_temp.t('[DEP] boşluktan oluşan isim', $q$INSERT INTO departments(name) VALUES ('   ')$q$, 'ERR:ck_departments_not_blank');
SELECT pg_temp.t('[DEP] NULL isim', $q$INSERT INTO departments(name) VALUES (NULL)$q$, 'ERR:null value');
SELECT pg_temp.t('[EMP] çift e-posta', $q$INSERT INTO employees(department_id,first_name,last_name,email,hire_date)
   SELECT department_id,'X','Y','ayse.celik@itops.local',CURRENT_DATE FROM departments LIMIT 1$q$, 'ERR:uq_employees_email');
SELECT pg_temp.t('[EMP] büyük harfli e-posta (Türkçe locale tuzağı)', $q$INSERT INTO employees(department_id,first_name,last_name,email,hire_date)
   SELECT department_id,'X','Y','INFO@X.COM',CURRENT_DATE FROM departments LIMIT 1$q$, 'ERR:ck_employees_email_lowercase');
SELECT pg_temp.t('[EMP] boş ad', $q$INSERT INTO employees(department_id,first_name,last_name,email,hire_date)
   SELECT department_id,' ','Y','x@x.com',CURRENT_DATE FROM departments LIMIT 1$q$, 'ERR:ck_employees_not_blank');
SELECT pg_temp.t('[EMP] olmayan departman', $q$INSERT INTO employees(department_id,first_name,last_name,email,hire_date)
   VALUES (999999,'X','Y','x@x.com',CURRENT_DATE)$q$, 'ERR:fk_employees_department');
SELECT pg_temp.t('[EMP] çalışanı olan departman silinemez', $q$DELETE FROM departments WHERE name='Muhasebe'$q$, 'ERR:fk_employees_department');
SELECT pg_temp.t('[EMP] çalışan fiziksel silinemez (trigger)', $q$DELETE FROM employees WHERE email='burak.arslan@itops.local'$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[EMP] UPDATE sonrası updated_at otomatik ilerler', $q$UPDATE employees SET phone='0500' WHERE email='can.ozturk@itops.local'$q$, 'OK',
   $q$SELECT updated_at > created_at FROM employees WHERE email='can.ozturk@itops.local'$q$);
SELECT pg_temp.t('[EMP] zimmetli çalışan pasife alınamaz', $q$UPDATE employees SET is_active=false WHERE email='ayse.celik@itops.local'$q$, 'ERR:iade edilmemiş zimmetli');
SELECT pg_temp.t('[EMP] pasife alınınca hesabı otomatik DISABLED', $q$UPDATE employees SET is_active=false WHERE email='burak.arslan@itops.local'$q$, 'OK',
   $q$SELECT account_status='DISABLED' FROM users WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$);
SELECT pg_temp.t('[EMP] yeniden aktifleştirme hesabı otomatik açmaz', $q$UPDATE employees SET is_active=true WHERE email='selin.yildiz@itops.local'$q$, 'OK',
   $q$SELECT account_status='DISABLED' FROM users WHERE user_id=pg_temp.u('selin.yildiz@itops.local')$q$);

-- ====================================================================== USERS
SELECT pg_temp.t('[USR] geçersiz rol', $q$INSERT INTO users(employee_id,password_hash,role,account_status) VALUES (pg_temp.e('fatma.sahin@itops.local'),pg_temp.h(),'SUPERUSER','PENDING')$q$, 'ERR:ck_users_role');
SELECT pg_temp.t('[USR] geçersiz hesap durumu', $q$INSERT INTO users(employee_id,password_hash,role,account_status) VALUES (pg_temp.e('fatma.sahin@itops.local'),pg_temp.h(),'EMPLOYEE','LOCKED')$q$, 'ERR:ck_users_account_status');
SELECT pg_temp.t('[USR] düz metin parola reddedilir', $q$INSERT INTO users(employee_id,password_hash,role,account_status) VALUES (pg_temp.e('fatma.sahin@itops.local'),'parola123','EMPLOYEE','PENDING')$q$, 'ERR:ck_users_password_bcrypt');
SELECT pg_temp.t('[USR] çalışan başına tek hesap', $q$INSERT INTO users(employee_id,password_hash,role,account_status) VALUES (pg_temp.e('ayse.celik@itops.local'),pg_temp.h(),'EMPLOYEE','PENDING')$q$, 'ERR:uq_users_employee');
SELECT pg_temp.t('[USR] negatif başarısız giriş sayısı', $q$UPDATE users SET failed_login_attempts=-1 WHERE user_id=pg_temp.u('can.ozturk@itops.local')$q$, 'ERR:ck_users_failed_attempts');
SELECT pg_temp.t('[USR] approved_by var, approved_at yok', $q$UPDATE users SET approved_by_id=pg_temp.u('ahmet.yilmaz@itops.local'), approved_at=NULL WHERE user_id=pg_temp.u('can.ozturk@itops.local')$q$, 'ERR:ck_users_approval_pair');
SELECT pg_temp.t('[USR] geçerli yeni hesap (PENDING)', $q$INSERT INTO users(employee_id,password_hash) VALUES (pg_temp.e('fatma.sahin@itops.local'),pg_temp.h())$q$, 'OK',
   $q$SELECT role='EMPLOYEE' AND account_status='PENDING' FROM users WHERE employee_id=pg_temp.e('fatma.sahin@itops.local')$q$);
SELECT pg_temp.t('[USR] onaysız PENDING -> ACTIVE', $q$UPDATE users SET account_status='ACTIVE' WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$, 'ERR:ADMIN kullanıcı');
SELECT pg_temp.t('[USR] ADMIN olmayan onaylayamaz', $q$UPDATE users SET account_status='ACTIVE', approved_by_id=pg_temp.u('elif.demir@itops.local'), approved_at=now() WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$, 'ERR:ADMIN kullanıcı');
SELECT pg_temp.t('[USR] ADMIN onayı ile PENDING -> ACTIVE', $q$UPDATE users SET account_status='ACTIVE', approved_by_id=pg_temp.u('ahmet.yilmaz@itops.local'), approved_at=now() WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$, 'OK',
   $q$SELECT account_status='ACTIVE' FROM users WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$);
SELECT pg_temp.t('[USR] kendi hesabını onaylayamaz', $q$UPDATE users SET account_status='ACTIVE', approved_by_id=user_id, approved_at=now() WHERE user_id=pg_temp.u('burak.arslan@itops.local')$q$, 'ERR:ADMIN kullanıcı');
SELECT pg_temp.t('[USR] pasif çalışanın hesabı ACTIVE yapılamaz', $q$UPDATE users SET account_status='ACTIVE' WHERE user_id=pg_temp.u('selin.yildiz@itops.local')$q$, 'ERR:Pasif çalışanın hesabı');
SELECT pg_temp.t('[USR] kullanıcı fiziksel silinemez', $q$DELETE FROM users WHERE user_id=pg_temp.u('can.ozturk@itops.local')$q$, 'ERR:kayıt silinemez');

-- ====================================================================== SUPPLIERS / PURCHASES / CATEGORIES
SELECT pg_temp.t('[SUP] aynı tedarikçi adı', $q$INSERT INTO suppliers(name) VALUES ('NetSistem Ticaret')$q$, 'ERR:uq_suppliers_name');
SELECT pg_temp.t('[SUP] büyük harfli e-posta', $q$INSERT INTO suppliers(name,email) VALUES ('Yeni A.Ş.','INFO@YENI.COM')$q$, 'ERR:ck_suppliers_email_lowercase');
SELECT pg_temp.t('[PUR] aynı tedarikçi + aynı fatura no', $q$INSERT INTO purchases(supplier_id,invoice_number,purchase_date,created_by_id)
   SELECT supplier_id,'INV-2025-0101',CURRENT_DATE,pg_temp.e('elif.demir@itops.local') FROM suppliers WHERE name='Anadolu Bilişim Ltd.'$q$, 'ERR:uq_purchases_supplier_invoice');
SELECT pg_temp.t('[PUR] farklı tedarikçide aynı fatura no serbest', $q$INSERT INTO purchases(supplier_id,invoice_number,purchase_date,created_by_id)
   SELECT supplier_id,'INV-2025-0101',CURRENT_DATE,pg_temp.e('elif.demir@itops.local') FROM suppliers WHERE name='NetSistem Ticaret'$q$, 'OK');
SELECT pg_temp.t('[PUR] olmayan tedarikçi', $q$INSERT INTO purchases(supplier_id,invoice_number,purchase_date,created_by_id) VALUES (99999,'X',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:fk_purchases_supplier');
SELECT pg_temp.t('[PUR] bir satın alma birden fazla cihaz içerir', 'SELECT 1', 'OK',
   $q$SELECT max(c) >= 4 FROM (SELECT count(*) c FROM assets WHERE purchase_id IS NOT NULL GROUP BY purchase_id) s$q$);
SELECT pg_temp.t('[CAT] aynı kategori adı', $q$INSERT INTO asset_categories(name) VALUES ('Yazıcı')$q$, 'ERR:uq_asset_categories_name');
SELECT pg_temp.t('[CAT] geçersiz spec_type', $q$INSERT INTO asset_categories(name,spec_type) VALUES ('Tablet','TABLET')$q$, 'ERR:ck_asset_categories_spec_type');
SELECT pg_temp.t('[CAT] bakım aralığı 0', $q$INSERT INTO asset_categories(name,maintenance_interval_days) VALUES ('Tablet',0)$q$, 'ERR:ck_asset_categories_interval');

-- ====================================================================== ASSETS
SELECT pg_temp.t('[AST] geçerli yeni cihaz AVAILABLE doğar', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model) SELECT 'T-1',category_id,spec_type,'B','M' FROM asset_categories WHERE name='Monitör'$q$, 'OK',
   $q$SELECT status='AVAILABLE' AND physical_condition='GOOD' FROM assets WHERE asset_tag='T-1'$q$);
SELECT pg_temp.t('[AST] çift asset_tag', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model) SELECT 'A-0001',category_id,spec_type,'B','M' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:uq_assets_asset_tag');
SELECT pg_temp.t('[AST] çift seri no', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,serial_number) SELECT 'T-2',category_id,spec_type,'B','M','SN-DL-0001' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:uq_assets_serial');
SELECT pg_temp.t('[AST] birden fazla NULL seri no serbest', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model) SELECT t,category_id,spec_type,'B','M' FROM asset_categories, (VALUES ('T-3'),('T-4')) v(t) WHERE name='Monitör'$q$, 'OK');
SELECT pg_temp.t('[AST] eski model durumu ACTIVE artık geçersiz', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,status) SELECT 'T-5',category_id,spec_type,'B','M','ACTIVE' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ck_assets_status');
SELECT pg_temp.t('[AST] geçersiz fiziksel durum', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,physical_condition) SELECT 'T-5',category_id,spec_type,'B','M','BROKEN' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ck_assets_condition');
SELECT pg_temp.t('[AST] negatif fiyat', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,purchase_price) SELECT 'T-5',category_id,spec_type,'B','M',-1 FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ck_assets_price');
SELECT pg_temp.t('[AST] garanti başlangıcı var, bitişi yok', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,warranty_start_date) SELECT 'T-5',category_id,spec_type,'B','M',CURRENT_DATE FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ck_assets_warranty_pair');
SELECT pg_temp.t('[AST] garanti bitişi başlangıçtan önce', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,warranty_start_date,warranty_end_date) SELECT 'T-5',category_id,spec_type,'B','M',CURRENT_DATE,CURRENT_DATE-1 FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ck_assets_warranty_order');
SELECT pg_temp.t('[AST] kategori / spec_type uyumsuzluğu (bileşik FK)', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model) SELECT 'T-5',category_id,'COMPUTER','B','M' FROM asset_categories WHERE name='Yazıcı'$q$, 'ERR:fk_assets_category');
SELECT pg_temp.t('[AST] olmayan satın alma', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,purchase_id) SELECT 'T-5',category_id,spec_type,'B','M',99999 FROM asset_categories WHERE name='Monitör'$q$, 'ERR:fk_assets_purchase');
SELECT pg_temp.t('[AST] zimmetsiz cihaz ASSIGNED doğamaz', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,status) SELECT 'T-5',category_id,spec_type,'B','M','ASSIGNED' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:ASSIGNED cihazın aktif zimmeti yok');
SELECT pg_temp.t('[AST] bakımsız cihaz IN_MAINTENANCE doğamaz', $q$INSERT INTO assets(asset_tag,category_id,spec_type,brand,model,status) SELECT 'T-5',category_id,spec_type,'B','M','IN_MAINTENANCE' FROM asset_categories WHERE name='Monitör'$q$, 'ERR:IN_MAINTENANCE durumu');
SELECT pg_temp.t('[AST] elle AVAILABLE -> ASSIGNED (zimmetsiz)', $q$UPDATE assets SET status='ASSIGNED' WHERE asset_tag='A-0004'$q$, 'ERR:ASSIGNED cihazın aktif zimmeti yok');
SELECT pg_temp.t('[AST] zimmetliyken elle AVAILABLE', $q$UPDATE assets SET status='AVAILABLE' WHERE asset_tag='A-0001'$q$, 'ERR:AVAILABLE olamaz');
SELECT pg_temp.t('[AST] açık bakımdayken elle AVAILABLE', $q$UPDATE assets SET status='AVAILABLE' WHERE asset_tag='A-0006'$q$, 'ERR:IN_MAINTENANCE durumu');
SELECT pg_temp.t('[AST] zimmetli cihaz emekliye ayrılamaz', $q$UPDATE assets SET status='RETIRED' WHERE asset_tag='A-0001'$q$, 'ERR:RETIRED cihazın');
SELECT pg_temp.t('[AST] boştaki cihaz emekliye ayrılabilir', $q$UPDATE assets SET status='RETIRED' WHERE asset_tag='A-0004'$q$, 'OK',
   $q$SELECT status='RETIRED' FROM assets WHERE asset_tag='A-0004'$q$);
SELECT pg_temp.t('[AST] emekli cihaz geri alınamaz (sonlu durum)', $q$UPDATE assets SET status='AVAILABLE' WHERE asset_tag='A-0014'$q$, 'ERR:emekliye ayrılmış');
SELECT pg_temp.t('[AST] cihaz fiziksel silinemez', $q$DELETE FROM assets WHERE asset_tag='A-0004'$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[AST] zimmetli cihaza departman (ortak) atanamaz', $q$UPDATE assets SET department_id=(SELECT min(department_id) FROM departments) WHERE asset_tag='A-0001'$q$, 'ERR:ortak kullanım');
SELECT pg_temp.t('[AST] zimmetli cihaz arızalı (FAULTY) işaretlenebilir', $q$UPDATE assets SET status='FAULTY' WHERE asset_tag='A-0001'$q$, 'OK');
SELECT pg_temp.t('[AST] updated_at otomatik', $q$UPDATE assets SET notes='x' WHERE asset_tag='A-0012'$q$, 'OK', $q$SELECT updated_at > created_at FROM assets WHERE asset_tag='A-0012'$q$);

-- ====================================================================== TEKNİK ÖZELLİKLER
SELECT pg_temp.t('[SPEC] yazıcı özelliği bilgisayar cihazına bağlanamaz', $q$INSERT INTO printer_specs(asset_id,printer_type) VALUES (pg_temp.a('A-0001'),'LASER')$q$, 'ERR:fk_printer_specs_asset');
SELECT pg_temp.t('[SPEC] bilgisayar özelliği yazıcı cihazına bağlanamaz', $q$INSERT INTO computer_specs(asset_id,computer_kind) VALUES (pg_temp.a('A-0007'),'LAPTOP')$q$, 'ERR:fk_computer_specs_asset');
SELECT pg_temp.t('[SPEC] spec_type elle değiştirilemez (CHECK)', $q$INSERT INTO computer_specs(asset_id,spec_type,computer_kind) VALUES (pg_temp.a('A-0007'),'PRINTER','LAPTOP')$q$, 'ERR:ck_computer_specs_type');
SELECT pg_temp.t('[SPEC] cihaz başına tek bilgisayar özelliği', $q$INSERT INTO computer_specs(asset_id,computer_kind) VALUES (pg_temp.a('A-0001'),'LAPTOP')$q$, 'ERR:pk_computer_specs');
SELECT pg_temp.t('[SPEC] geçersiz computer_kind', $q$UPDATE computer_specs SET computer_kind='TABLET' WHERE asset_id=pg_temp.a('A-0001')$q$, 'ERR:ck_computer_specs_kind');
SELECT pg_temp.t('[SPEC] RAM 0', $q$UPDATE computer_specs SET ram_gb=0 WHERE asset_id=pg_temp.a('A-0001')$q$, 'ERR:ck_computer_specs_ram');
SELECT pg_temp.t('[SPEC] geçersiz depolama türü', $q$UPDATE computer_specs SET storage_type='FLOPPY' WHERE asset_id=pg_temp.a('A-0001')$q$, 'ERR:ck_computer_specs_storage_type');
SELECT pg_temp.t('[SPEC] geçersiz yazıcı türü', $q$UPDATE printer_specs SET printer_type='3D' WHERE asset_id=pg_temp.a('A-0007')$q$, 'ERR:ck_printer_specs_printer_type');
SELECT pg_temp.t('[SPEC] geçersiz IP adresi', $q$UPDATE printer_specs SET ip_address='999.1.1.1' WHERE asset_id=pg_temp.a('A-0007')$q$, 'ERR:inet');
SELECT pg_temp.t('[SPEC] geçersiz ağ cihazı türü', $q$UPDATE network_device_specs SET device_type='HUB' WHERE asset_id=pg_temp.a('A-0009')$q$, 'ERR:ck_network_device_specs_device_type');
SELECT pg_temp.t('[SPEC] monitör boyutu 0', $q$UPDATE monitor_specs SET screen_size_inch=0 WHERE asset_id=pg_temp.a('A-0011')$q$, 'ERR:ck_monitor_specs_size');
SELECT pg_temp.t('[SPEC] cihaz + doğru özellik tablosu birlikte eklenir', $q$
   INSERT INTO assets(asset_tag,category_id,spec_type,brand,model) SELECT 'T-9',category_id,spec_type,'Dell','U2723' FROM asset_categories WHERE name='Monitör';
   INSERT INTO monitor_specs(asset_id,screen_size_inch,panel_type) VALUES (pg_temp.a('T-9'),27,'IPS')$q$, 'OK');
SELECT pg_temp.t('[SPEC] özelliği olan cihazın spec_type''ı değiştirilemez', $q$UPDATE assets SET category_id=(SELECT category_id FROM asset_categories WHERE name='Yazıcı'), spec_type='PRINTER' WHERE asset_tag='A-0001'$q$, 'ERR:fk_computer_specs_asset');

-- ====================================================================== KONUM GEÇMİŞİ
SELECT pg_temp.t('[LOK] yeni konum eklenince öncekini kapatır, tek güncel konum kalır', $q$
   INSERT INTO asset_location_history(asset_id,building,floor,changed_by_id) VALUES (pg_temp.a('A-0004'),'Merkez Bina','3',pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT (SELECT count(*) FROM asset_location_history WHERE asset_id=pg_temp.a('A-0004') AND valid_to IS NULL) = 1
        AND (SELECT count(*) FROM asset_location_history WHERE asset_id=pg_temp.a('A-0004')) = 2
        AND (SELECT building||'/'||floor FROM asset_location_history WHERE asset_id=pg_temp.a('A-0004') AND valid_to IS NULL) = 'Merkez Bina/3'$q$);
SELECT pg_temp.t('[LOK] trigger devre dışıyken bile iki güncel konum yasak (unique index)', $q$
   SET LOCAL session_replication_role = replica;
   INSERT INTO asset_location_history(asset_id,building,changed_by_id) VALUES (pg_temp.a('A-0004'),'X',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:uq_location_current_asset');
SELECT pg_temp.t('[LOK] geçmiş konum metni değiştirilemez', $q$UPDATE asset_location_history SET building='Gizli' WHERE asset_id=pg_temp.a('A-0004')$q$, 'ERR:Konum geçmişi değiştirilemez');
SELECT pg_temp.t('[LOK] konum kaydı silinemez', $q$DELETE FROM asset_location_history WHERE asset_id=pg_temp.a('A-0004')$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[LOK] valid_to < valid_from', $q$INSERT INTO asset_location_history(asset_id,building,valid_from,valid_to,changed_by_id) VALUES (pg_temp.a('A-0012'),'X',now(),now()-interval '1 day',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_location_period');
SELECT pg_temp.t('[LOK] önceki konumdan eski tarihli yeni konum reddedilir', $q$INSERT INTO asset_location_history(asset_id,building,valid_from,changed_by_id) VALUES (pg_temp.a('A-0004'),'X',now()-interval '1000 days',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_location_period');
SELECT pg_temp.t('[LOK] boş konum', $q$INSERT INTO asset_location_history(asset_id,building,changed_by_id) VALUES (pg_temp.a('A-0004'),' ',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_location_not_blank');

-- ====================================================================== ZİMMET / İADE
SELECT pg_temp.t('[ZMT] AVAILABLE cihaz zimmetlenir -> ASSIGNED + bildirim', $q$SELECT fn_assign_asset(pg_temp.a('A-0004'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'),'NEW')$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0004')='ASSIGNED'
        AND EXISTS (SELECT 1 FROM notifications WHERE notification_type='ASSET_ASSIGNED' AND asset_id=pg_temp.a('A-0004'))
        AND (SELECT physical_condition FROM assets WHERE asset_tag='A-0004')='NEW'$q$);
SELECT pg_temp.t('[ZMT] zaten zimmetli cihaz tekrar zimmetlenemez', $q$SELECT fn_assign_asset(pg_temp.a('A-0001'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:yalnızca AVAILABLE zimmetlenebilir');
SELECT pg_temp.t('[ZMT] bakımdaki cihaz zimmetlenemez', $q$SELECT fn_assign_asset(pg_temp.a('A-0006'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:durumu IN_MAINTENANCE');
SELECT pg_temp.t('[ZMT] arızalı (FAULTY) cihaz zimmetlenemez', $q$SELECT fn_assign_asset(pg_temp.a('A-0015'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:durumu FAULTY');
SELECT pg_temp.t('[ZMT] emekli cihaz zimmetlenemez', $q$SELECT fn_assign_asset(pg_temp.a('A-0014'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:durumu RETIRED');
SELECT pg_temp.t('[ZMT] ortak kullanım cihazı kişiye zimmetlenemez', $q$SELECT fn_assign_asset(pg_temp.a('A-0007'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ortak kullanım cihazıdır');
SELECT pg_temp.t('[ZMT] pasif çalışana zimmet yapılamaz', $q$SELECT fn_assign_asset(pg_temp.a('A-0004'),pg_temp.e('selin.yildiz@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:Pasif çalışana');
SELECT pg_temp.t('[ZMT] zimmet kaydı iade edilmiş olarak açılamaz', $q$INSERT INTO assignments(asset_id,employee_id,assigned_by_id,returned_at,returned_by_id,return_type,return_condition) VALUES (pg_temp.a('A-0004'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'),now(),pg_temp.e('elif.demir@itops.local'),'RETURN','GOOD')$q$, 'ERR:aktif olarak açılmalıdır');
SELECT pg_temp.t('[ZMT] trigger devre dışıyken bile iki aktif zimmet yasak (unique index)', $q$
   SET LOCAL session_replication_role = replica;
   INSERT INTO assignments(asset_id,employee_id,assigned_by_id) VALUES (pg_temp.a('A-0001'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:uq_assignments_active_asset');
SELECT pg_temp.t('[ZMT] sağlam iade -> AVAILABLE', $q$SELECT fn_return_asset((SELECT assignment_id FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL),pg_temp.e('elif.demir@itops.local'),'RETURN','GOOD')$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0001')='AVAILABLE'$q$);
SELECT pg_temp.t('[ZMT] hasarlı iade de AVAILABLE yapar (kural); hasar DAMAGED + açıklama ile kaydedilir', $q$SELECT fn_return_asset((SELECT assignment_id FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL),pg_temp.e('elif.demir@itops.local'),'RETURN','DAMAGED','Kasa çatlak')$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0001')='AVAILABLE' AND (SELECT physical_condition FROM assets WHERE asset_tag='A-0001')='DAMAGED'$q$);
SELECT pg_temp.t('[ZMT] hasarlı iadede açıklama zorunlu', $q$SELECT fn_return_asset((SELECT assignment_id FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL),pg_temp.e('elif.demir@itops.local'),'RETURN','DAMAGED')$q$, 'ERR:ck_assignments_damage_required');
SELECT pg_temp.t('[ZMT] yarım iade kaydı (returned_by yok)', $q$UPDATE assignments SET returned_at=now(), return_type='RETURN', return_condition='GOOD' WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL$q$, 'ERR:ck_assignments_return_all_or_none');
SELECT pg_temp.t('[ZMT] iade zamanı zimmet zamanından önce olamaz', $q$UPDATE assignments SET returned_at=assigned_at-interval '1 day', returned_by_id=pg_temp.e('elif.demir@itops.local'), return_type='RETURN', return_condition='GOOD' WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL$q$, 'ERR:ck_assignments_dates');
SELECT pg_temp.t('[ZMT] geçersiz iade türü', $q$UPDATE assignments SET returned_at=now(), returned_by_id=pg_temp.e('elif.demir@itops.local'), return_type='LOST', return_condition='GOOD' WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL$q$, 'ERR:ck_assignments_return_type');
SELECT pg_temp.t('[ZMT] geçersiz teslim durumu', $q$INSERT INTO assignments(asset_id,employee_id,assigned_by_id,delivery_condition) VALUES (pg_temp.a('A-0004'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'),'SHINY')$q$, 'ERR:ck_assignments_delivery_condition');
SELECT pg_temp.t('[ZMT] teslim onayı zimmetten önce olamaz', $q$INSERT INTO assignments(asset_id,employee_id,assigned_by_id,acknowledged_at) VALUES (pg_temp.a('A-0004'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'),now()-interval '1 day')$q$, 'ERR:ck_assignments_ack');
SELECT pg_temp.t('[ZMT] iade edilmiş zimmet kaydı değiştirilemez', $q$UPDATE assignments SET notes='geriye dönük' WHERE asset_id=pg_temp.a('A-0014')$q$, 'ERR:edilmiş zimmet kaydı');
SELECT pg_temp.t('[ZMT] aktif zimmette çalışan değiştirilemez', $q$UPDATE assignments SET employee_id=pg_temp.e('can.ozturk@itops.local') WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL$q$, 'ERR:değiştirilemez');
SELECT pg_temp.t('[ZMT] zimmet kaydı silinemez', $q$DELETE FROM assignments WHERE asset_id=pg_temp.a('A-0014')$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[ZMT] bakımdaki cihaz iade edilince IN_MAINTENANCE kalır', $q$SELECT fn_return_asset((SELECT assignment_id FROM assignments WHERE asset_id=pg_temp.a('A-0006') AND returned_at IS NULL),pg_temp.e('elif.demir@itops.local'),'RETURN','GOOD')$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0006')='IN_MAINTENANCE'$q$);
SELECT pg_temp.t('[ZMT] devir (transfer) tek transaction: iade TRANSFER + yeni zimmet', $q$SELECT fn_transfer_asset(pg_temp.a('A-0001'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0001')='ASSIGNED'
        AND (SELECT employee_id FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL)=pg_temp.e('can.ozturk@itops.local')
        AND (SELECT count(*) FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND return_type='TRANSFER')=1$q$);
SELECT pg_temp.t('[ZMT] devir hata verirse ilk adım da geri alınır (atomiklik)', $q$
   DO $x$ DECLARE v_ok BOOLEAN; BEGIN
     BEGIN PERFORM fn_transfer_asset(pg_temp.a('A-0001'),pg_temp.e('selin.yildiz@itops.local'),pg_temp.e('elif.demir@itops.local'));
     EXCEPTION WHEN OTHERS THEN NULL; END;
     SELECT (SELECT status FROM assets WHERE asset_tag='A-0001')='ASSIGNED'
        AND (SELECT employee_id FROM assignments WHERE asset_id=pg_temp.a('A-0001') AND returned_at IS NULL)=pg_temp.e('ayse.celik@itops.local')
        INTO v_ok;
     IF NOT v_ok THEN RAISE EXCEPTION 'atomiklik bozuldu'; END IF;
   END $x$$q$, 'OK');
SELECT pg_temp.t('[ZMT] aktif zimmeti olmayan cihaz devredilemez', $q$SELECT fn_transfer_asset(pg_temp.a('A-0012'),pg_temp.e('can.ozturk@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:Devredilecek aktif zimmet yok');

-- ====================================================================== BAKIM
SELECT pg_temp.t('[BKM] bakım başlayınca boştaki cihaz IN_MAINTENANCE olur (started_date otomatik)', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0004')='IN_MAINTENANCE' AND (SELECT started_date IS NOT NULL FROM maintenance_records WHERE asset_id=pg_temp.a('A-0004') AND status='IN_PROGRESS')$q$);
SELECT pg_temp.t('[BKM] zimmetli cihazda bakım: IN_MAINTENANCE olur, zimmet sürer', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0002'),'PREVENTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0002')='IN_MAINTENANCE' AND EXISTS (SELECT 1 FROM assignments WHERE asset_id=pg_temp.a('A-0002') AND returned_at IS NULL)$q$);
SELECT pg_temp.t('[BKM] aynı cihazda ikinci açık bakım (IN_PROGRESS)', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0006'),'PREVENTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:uq_maintenance_open_asset');
SELECT pg_temp.t('[BKM] aynı cihazda ikinci açık bakım (WAITING)', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,started_date,updated_by_id) VALUES (pg_temp.a('A-0006'),'PREVENTIVE','WAITING',CURRENT_DATE,CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:uq_maintenance_open_asset');
SELECT pg_temp.t('[BKM] PLANNED kayıtlar sınırsız; ikincisini başlatmak yasak', $q$
   INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0006'),'PREVENTIVE','PLANNED',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'));
   UPDATE maintenance_records SET status='IN_PROGRESS', started_date=CURRENT_DATE WHERE asset_id=pg_temp.a('A-0006') AND status='PLANNED'$q$, 'ERR:uq_maintenance_open_asset');
SELECT pg_temp.t('[BKM] emekli cihaza bakım açılamaz', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0014'),'CORRECTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:Emekli');
SELECT pg_temp.t('[BKM] bakım bitince zimmetli cihaz ASSIGNED''a döner', $q$UPDATE maintenance_records SET status='COMPLETED', updated_by_id=pg_temp.e('mehmet.kaya@itops.local') WHERE asset_id=pg_temp.a('A-0006') AND status='IN_PROGRESS'$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0006')='ASSIGNED' AND (SELECT completed_date IS NOT NULL FROM maintenance_records WHERE asset_id=pg_temp.a('A-0006') AND status='COMPLETED' AND maintenance_type='CORRECTIVE')$q$);
SELECT pg_temp.t('[BKM] bakım bitince zimmetsiz cihaz AVAILABLE olur', $q$
   INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0012'),'CORRECTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'));
   UPDATE maintenance_records SET status='COMPLETED', updated_by_id=pg_temp.e('elif.demir@itops.local') WHERE asset_id=pg_temp.a('A-0012') AND status='IN_PROGRESS'$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0012')='AVAILABLE'$q$);
SELECT pg_temp.t('[BKM] iptal edilen bakım cihazı serbest bırakır', $q$
   INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0012'),'CORRECTIVE','IN_PROGRESS',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'));
   UPDATE maintenance_records SET status='CANCELLED', updated_by_id=pg_temp.e('elif.demir@itops.local') WHERE asset_id=pg_temp.a('A-0012') AND status='IN_PROGRESS'$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0012')='AVAILABLE'$q$);
SELECT pg_temp.t('[BKM] arızalı (FAULTY) cihaz onarılınca AVAILABLE olur', $q$
   UPDATE maintenance_records SET status='IN_PROGRESS', started_date=CURRENT_DATE, updated_by_id=pg_temp.e('elif.demir@itops.local') WHERE asset_id=pg_temp.a('A-0015') AND status='PLANNED';
   UPDATE maintenance_records SET status='COMPLETED', cost=1200, updated_by_id=pg_temp.e('elif.demir@itops.local') WHERE asset_id=pg_temp.a('A-0015') AND status='IN_PROGRESS'$q$, 'OK',
   $q$SELECT (SELECT status FROM assets WHERE asset_tag='A-0015')='AVAILABLE'$q$);
SELECT pg_temp.t('[BKM] PLANNED -> COMPLETED geçersiz geçiş', $q$UPDATE maintenance_records SET status='COMPLETED' WHERE asset_id=pg_temp.a('A-0009') AND status='PLANNED'$q$, 'ERR:Geçersiz bakım durum geçişi');
SELECT pg_temp.t('[BKM] tamamlanmış bakım yeniden açılamaz', $q$UPDATE maintenance_records SET status='IN_PROGRESS' WHERE asset_id=pg_temp.a('A-0013') AND status='COMPLETED'$q$, 'ERR:Kapanmış bakım');
SELECT pg_temp.t('[BKM] kapanmış bakımın alanı değiştirilemez', $q$UPDATE maintenance_records SET cost=1 WHERE asset_id=pg_temp.a('A-0013') AND status='COMPLETED'$q$, 'ERR:Kapanmış bakım');
SELECT pg_temp.t('[BKM] bakım kaydının cihazı değiştirilemez', $q$UPDATE maintenance_records SET asset_id=pg_temp.a('A-0004') WHERE asset_id=pg_temp.a('A-0009') AND status='PLANNED'$q$, 'ERR:cihazı değiştirilemez');
SELECT pg_temp.t('[BKM] eski tür REPAIR artık geçersiz', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'REPAIR',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_type');
-- Not: geçersiz durum aynı anda ck_maintenance_started'ı da ihlal eder; PostgreSQL ada göre ilk ihlal edilen CHECK'i raporlar.
SELECT pg_temp.t('[BKM] geçersiz durum (PAUSED) reddedilir', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE','PAUSED',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_st');
SELECT pg_temp.t('[BKM] garanti kapsamlı bakım maliyeti toplam maliyete eklenmez', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,started_date,completed_date,cost,covered_by_warranty,updated_by_id) VALUES (pg_temp.a('A-0012'),'CORRECTIVE','COMPLETED',CURRENT_DATE,CURRENT_DATE,CURRENT_DATE,900,true,pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT fn_asset_total_maintenance_cost(pg_temp.a('A-0012')) = 0$q$);
SELECT pg_temp.t('[BKM] negatif maliyet', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,scheduled_date,cost,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE',CURRENT_DATE,-5,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_cost');
SELECT pg_temp.t('[BKM] PLANNED kayıtta started_date olamaz', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,started_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE','PLANNED',CURRENT_DATE,CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_started');
SELECT pg_temp.t('[BKM] bitiş başlangıçtan önce olamaz', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,started_date,completed_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE','COMPLETED',CURRENT_DATE,CURRENT_DATE,CURRENT_DATE-1,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_dates');
SELECT pg_temp.t('[BKM] CANCELLED kayıtta completed_date olamaz', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,status,scheduled_date,completed_date,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE','CANCELLED',CURRENT_DATE,CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_maintenance_completed');
SELECT pg_temp.t('[BKM] bakıma ADMIN/EMPLOYEE atanamaz (yalnızca IT_STAFF)', $q$INSERT INTO maintenance_records(asset_id,maintenance_type,scheduled_date,assigned_to_id,updated_by_id) VALUES (pg_temp.a('A-0004'),'PREVENTIVE',CURRENT_DATE,pg_temp.e('ayse.celik@itops.local'),pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:IT_STAFF');
SELECT pg_temp.t('[BKM] başka cihazın talebine bağlanamaz (bileşik FK)', $q$INSERT INTO maintenance_records(asset_id,ticket_id,maintenance_type,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0004'),pg_temp.tk('Laptop ekranı titriyor'),'CORRECTIVE',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:fk_maintenance_ticket');
SELECT pg_temp.t('[BKM] başka cihazın arıza kaydına bağlanamaz (bileşik FK)', $q$INSERT INTO maintenance_records(asset_id,fault_id,maintenance_type,scheduled_date,updated_by_id) VALUES (pg_temp.a('A-0004'),(SELECT min(fault_id) FROM fault_records WHERE asset_id=pg_temp.a('A-0001')),'CORRECTIVE',CURRENT_DATE,pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:fk_maintenance_fault');
SELECT pg_temp.t('[BKM] bakım kaydı silinemez', $q$DELETE FROM maintenance_records WHERE asset_id=pg_temp.a('A-0013')$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[BKM] durum geçmişi otomatik: tam yaşam döngüsü 5 satır', 'SELECT 1', 'OK',
   $q$SELECT count(*)=5 AND bool_and(old_status IS NOT DISTINCT FROM prev_new) FROM (
        SELECT h.*, lag(new_status) OVER (ORDER BY history_id) AS prev_new FROM maintenance_status_history h
        JOIN maintenance_records m USING (maintenance_id) WHERE m.asset_id=pg_temp.a('A-0001') AND m.maintenance_type='CORRECTIVE') s$q$);
SELECT pg_temp.t('[BKM] bakım durum geçmişi UPDATE yasak', $q$UPDATE maintenance_status_history SET new_status='PLANNED'$q$, 'ERR:append-only');
SELECT pg_temp.t('[BKM] bakım durum geçmişi DELETE yasak', $q$DELETE FROM maintenance_status_history$q$, 'ERR:append-only');
SELECT pg_temp.t('[BKM] bakım durum geçmişi TRUNCATE yasak', $q$TRUNCATE maintenance_status_history$q$, 'ERR:append-only');

-- ====================================================================== DESTEK TALEPLERİ
SELECT pg_temp.t('[TKT] yeni talep OPEN açılır, geçmişe NULL -> OPEN yazılır', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'REQUEST','Test talebi',pg_temp.e('ayse.celik@itops.local'))$q$, 'OK',
   $q$SELECT (SELECT count(*) FROM ticket_status_history WHERE ticket_id=pg_temp.tk('Test talebi'))=1
        AND (SELECT old_status IS NULL AND new_status='OPEN' FROM ticket_status_history WHERE ticket_id=pg_temp.tk('Test talebi'))$q$);
SELECT pg_temp.t('[TKT] IN_PROGRESS olarak açılamaz', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,status,assigned_to_id,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'REQUEST','X','IN_PROGRESS',pg_temp.e('elif.demir@itops.local'),pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:OPEN durumunda açılmalıdır');
SELECT pg_temp.t('[TKT] geçersiz öncelik', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,priority,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'REQUEST','X','URGENT',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:ck_tickets_priority');
SELECT pg_temp.t('[TKT] geçersiz tür', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'QUESTION','X',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:ck_tickets_type');
SELECT pg_temp.t('[TKT] geçersiz kategori', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,category,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'REQUEST','X','CLEANING',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:ck_tickets_category');
SELECT pg_temp.t('[TKT] boş başlık', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),'REQUEST','  ',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:ck_tickets_not_blank');
SELECT pg_temp.t('[TKT] pasif çalışan talep açamaz', $q$INSERT INTO support_tickets(requester_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('selin.yildiz@itops.local'),'REQUEST','X',pg_temp.e('selin.yildiz@itops.local'))$q$, 'ERR:Pasif çalışan');
SELECT pg_temp.t('[TKT] olmayan cihaz', $q$INSERT INTO support_tickets(requester_id,asset_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),99999,'REQUEST','X',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:fk_tickets_asset');
SELECT pg_temp.t('[TKT] EMPLOYEE role sahip çalışana atanamaz', $q$INSERT INTO support_tickets(requester_id,assigned_to_id,ticket_type,title,updated_by_id) VALUES (pg_temp.e('ayse.celik@itops.local'),pg_temp.e('can.ozturk@itops.local'),'REQUEST','X',pg_temp.e('ayse.celik@itops.local'))$q$, 'ERR:IT_STAFF');
SELECT pg_temp.t('[TKT] ADMIN''e atanamaz (yalnızca IT_STAFF)', $q$UPDATE support_tickets SET assigned_to_id=pg_temp.e('ahmet.yilmaz@itops.local') WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:IT_STAFF');
SELECT pg_temp.t('[TKT] atamasız IN_PROGRESS olamaz', $q$UPDATE support_tickets SET status='IN_PROGRESS' WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:ck_tickets_assignee_required');
SELECT pg_temp.t('[TKT] OPEN -> IN_PROGRESS (atamalı) + geçmiş + atama bildirimi', $q$UPDATE support_tickets SET status='IN_PROGRESS', assigned_to_id=pg_temp.e('elif.demir@itops.local'), updated_by_id=pg_temp.e('elif.demir@itops.local') WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'OK',
   $q$SELECT (SELECT old_status='OPEN' AND new_status='IN_PROGRESS' FROM ticket_status_history WHERE ticket_id=pg_temp.tk('Yeni muhasebe yazılımı lisansı') ORDER BY history_id DESC LIMIT 1)
        AND EXISTS (SELECT 1 FROM notifications WHERE notification_type='TICKET_ASSIGNED' AND ticket_id=pg_temp.tk('Yeni muhasebe yazılımı lisansı') AND recipient_id=pg_temp.u('elif.demir@itops.local'))$q$);
SELECT pg_temp.t('[TKT] OPEN -> RESOLVED geçersiz geçiş', $q$UPDATE support_tickets SET status='RESOLVED', resolution_note='x' WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:Geçersiz talep durum geçişi');
SELECT pg_temp.t('[TKT] OPEN -> CLOSED (iptal) notlu serbest', $q$UPDATE support_tickets SET status='CLOSED', resolution_note='Vazgeçildi' WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'OK');
SELECT pg_temp.t('[TKT] notsuz kapatma reddedilir', $q$UPDATE support_tickets SET status='CLOSED' WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:ck_tickets_resolution_note');
SELECT pg_temp.t('[TKT] çözüm notsuz RESOLVED', $q$UPDATE support_tickets SET status='RESOLVED' WHERE title='Masaüstü bilgisayar açılmıyor'$q$, 'ERR:ck_tickets_resolution_note');
SELECT pg_temp.t('[TKT] IN_PROGRESS -> RESOLVED: resolved_at otomatik', $q$UPDATE support_tickets SET status='RESOLVED', resolution_note='Güç kaynağı değişti' WHERE title='Masaüstü bilgisayar açılmıyor'$q$, 'OK',
   $q$SELECT resolved_at IS NOT NULL AND fn_ticket_resolution_time(ticket_id) > interval '0' FROM support_tickets WHERE title='Masaüstü bilgisayar açılmıyor'$q$);
SELECT pg_temp.t('[TKT] IN_PROGRESS -> WAITING + talep sahibine durum bildirimi', $q$UPDATE support_tickets SET status='WAITING', updated_by_id=pg_temp.e('mehmet.kaya@itops.local') WHERE title='Masaüstü bilgisayar açılmıyor'$q$, 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM notifications WHERE notification_type='TICKET_STATUS_CHANGED' AND ticket_id=pg_temp.tk('Masaüstü bilgisayar açılmıyor') AND recipient_id=pg_temp.u('zeynep.aydin@itops.local'))$q$);
SELECT pg_temp.t('[TKT] IN_PROGRESS -> OPEN geri dönüş yok', $q$UPDATE support_tickets SET status='OPEN' WHERE title='Masaüstü bilgisayar açılmıyor'$q$, 'ERR:Geçersiz talep durum geçişi');
SELECT pg_temp.t('[TKT] RESOLVED talep yeniden açılamaz', $q$UPDATE support_tickets SET status='IN_PROGRESS' WHERE title='VPN bağlanmıyor'$q$, 'ERR:Geçersiz talep durum geçişi');
SELECT pg_temp.t('[TKT] RESOLVED -> CLOSED serbest, resolved_at korunur', $q$UPDATE support_tickets SET status='CLOSED', updated_by_id=pg_temp.e('can.ozturk@itops.local') WHERE title='VPN bağlanmıyor'$q$, 'OK',
   $q$SELECT resolved_at IS NOT NULL FROM support_tickets WHERE title='VPN bağlanmıyor'$q$);
SELECT pg_temp.t('[TKT] kapatılmış talep değiştirilemez', $q$UPDATE support_tickets SET title='Yeni başlık' WHERE title='Laptop ekranı titriyor'$q$, 'ERR:Kapatılmış talep');
SELECT pg_temp.t('[TKT] talebi açan kişi değiştirilemez', $q$UPDATE support_tickets SET requester_id=pg_temp.e('can.ozturk@itops.local') WHERE title='Masaüstü bilgisayar açılmıyor'$q$, 'ERR:değiştirilemez');
SELECT pg_temp.t('[TKT] açık talebe resolved_at yazılamaz', $q$UPDATE support_tickets SET resolved_at=now() WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:ck_tickets_resolved_consistency');
SELECT pg_temp.t('[TKT] talep fiziksel silinemez', $q$DELETE FROM support_tickets WHERE title='Yeni muhasebe yazılımı lisansı'$q$, 'ERR:kayıt silinemez');
SELECT pg_temp.t('[TKT] durum geçmişi UPDATE yasak', $q$UPDATE ticket_status_history SET new_status='OPEN'$q$, 'ERR:append-only');
SELECT pg_temp.t('[TKT] durum geçmişi DELETE yasak', $q$DELETE FROM ticket_status_history$q$, 'ERR:append-only');
SELECT pg_temp.t('[TKT] durum geçmişi TRUNCATE yasak', $q$TRUNCATE ticket_status_history$q$, 'ERR:append-only');
SELECT pg_temp.t('[TKT] her talepte mevcut durum = geçmişin son durumu', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM support_tickets t WHERE t.status <>
        (SELECT new_status FROM ticket_status_history h WHERE h.ticket_id=t.ticket_id ORDER BY history_id DESC LIMIT 1))$q$);
SELECT pg_temp.t('[TKT] geçmiş zinciri sürekli (old_status = önceki new_status)', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM (SELECT old_status, lag(new_status) OVER (PARTITION BY ticket_id ORDER BY history_id) prev FROM ticket_status_history) s
        WHERE old_status IS DISTINCT FROM prev)$q$);
SELECT pg_temp.t('[TKT] yorum boş olamaz', $q$INSERT INTO ticket_comments(ticket_id,author_id,body) VALUES (pg_temp.tk('VPN bağlanmıyor'),pg_temp.e('ayse.celik@itops.local'),' ')$q$, 'ERR:ck_comments_not_blank');
SELECT pg_temp.t('[TKT] olmayan talebe yorum', $q$INSERT INTO ticket_comments(ticket_id,author_id,body) VALUES (99999,pg_temp.e('ayse.celik@itops.local'),'x')$q$, 'ERR:fk_comments_ticket');
SELECT pg_temp.t('[TKT] geçerli yorum', $q$INSERT INTO ticket_comments(ticket_id,author_id,body) VALUES (pg_temp.tk('VPN bağlanmıyor'),pg_temp.e('ayse.celik@itops.local'),'Teşekkürler')$q$, 'OK');

-- ====================================================================== ARIZA KAYITLARI
SELECT pg_temp.t('[ARZ] bağımsız (talepsiz) arıza kaydı', $q$INSERT INTO fault_records(asset_id,reported_by_id,description) VALUES (pg_temp.a('A-0004'),pg_temp.e('elif.demir@itops.local'),'Fan gürültülü')$q$, 'OK');
SELECT pg_temp.t('[ARZ] talebe bağlı arıza kaydı (aynı cihaz)', $q$INSERT INTO fault_records(asset_id,ticket_id,reported_by_id,description) VALUES (pg_temp.a('A-0002'),NULL,pg_temp.e('can.ozturk@itops.local'),'x')$q$, 'OK');
SELECT pg_temp.t('[ARZ] başka cihazın talebine bağlanamaz (bileşik FK)', $q$INSERT INTO fault_records(asset_id,ticket_id,reported_by_id,description) VALUES (pg_temp.a('A-0004'),pg_temp.tk('Laptop ekranı titriyor'),pg_temp.e('elif.demir@itops.local'),'x')$q$, 'ERR:fk_faults_ticket');
SELECT pg_temp.t('[ARZ] cihazsız talebe arıza kaydı bağlanamaz', $q$INSERT INTO fault_records(asset_id,ticket_id,reported_by_id,description) VALUES (pg_temp.a('A-0004'),pg_temp.tk('Yeni muhasebe yazılımı lisansı'),pg_temp.e('elif.demir@itops.local'),'x')$q$, 'ERR:fk_faults_ticket');
SELECT pg_temp.t('[ARZ] geçersiz arıza türü', $q$INSERT INTO fault_records(asset_id,reported_by_id,description,fault_type) VALUES (pg_temp.a('A-0004'),pg_temp.e('elif.demir@itops.local'),'x','MAGIC')$q$, 'ERR:ck_faults_type');
SELECT pg_temp.t('[ARZ] neden / yapılan işlem / sonuç alanları kaydedilir', $q$UPDATE fault_records SET status='RESOLVED', cause='Toz', action_taken='Temizlik', resolution_note='Giderildi', resolved_at=now() WHERE asset_id=pg_temp.a('A-0006')$q$, 'OK',
   $q$SELECT cause='Toz' AND action_taken='Temizlik' FROM fault_records WHERE asset_id=pg_temp.a('A-0006')$q$);
SELECT pg_temp.t('[ARZ] geçersiz önem derecesi', $q$INSERT INTO fault_records(asset_id,reported_by_id,description,severity) VALUES (pg_temp.a('A-0004'),pg_temp.e('elif.demir@itops.local'),'x','BLOCKER')$q$, 'ERR:ck_faults_severity');
SELECT pg_temp.t('[ARZ] boş açıklama', $q$INSERT INTO fault_records(asset_id,reported_by_id,description) VALUES (pg_temp.a('A-0004'),pg_temp.e('elif.demir@itops.local'),' ')$q$, 'ERR:ck_faults_description_not_blank');
SELECT pg_temp.t('[ARZ] geçersiz durum', $q$UPDATE fault_records SET status='CLOSED' WHERE asset_id=pg_temp.a('A-0006')$q$, 'ERR:ck_faults_status');
SELECT pg_temp.t('[ARZ] RESOLVED ama resolved_at yok', $q$UPDATE fault_records SET status='RESOLVED', resolution_note='x' WHERE asset_id=pg_temp.a('A-0006')$q$, 'ERR:ck_faults_resolved_consistency');
SELECT pg_temp.t('[ARZ] RESOLVED ama çözüm notu yok', $q$UPDATE fault_records SET status='RESOLVED', resolved_at=now() WHERE asset_id=pg_temp.a('A-0006')$q$, 'ERR:ck_faults_resolution_note');
SELECT pg_temp.t('[ARZ] çözüm tarihi bildirim tarihinden önce', $q$UPDATE fault_records SET status='RESOLVED', resolution_note='x', resolved_at=reported_at-interval '1 day' WHERE asset_id=pg_temp.a('A-0006')$q$, 'ERR:ck_faults_resolved_order');
SELECT pg_temp.t('[ARZ] arıza kaydı silinemez', $q$DELETE FROM fault_records WHERE asset_id=pg_temp.a('A-0006')$q$, 'ERR:kayıt silinemez');

-- ====================================================================== GARANTİ SERVİSİ
SELECT pg_temp.t('[GRN] garanti süresi içinde kapsamlı servis', $q$INSERT INTO warranty_service_records(asset_id,sent_date,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),CURRENT_DATE,'Klavye arızası',pg_temp.e('elif.demir@itops.local'))$q$, 'OK');
SELECT pg_temp.t('[GRN] garanti bitmiş cihaz "garanti kapsamında" işaretlenemez', $q$INSERT INTO warranty_service_records(asset_id,sent_date,issue_description,created_by_id) VALUES (pg_temp.a('A-0007'),CURRENT_DATE,'x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:garanti süresi dışında');
SELECT pg_temp.t('[GRN] garanti bitmiş cihaz ücretli servise gidebilir', $q$INSERT INTO warranty_service_records(asset_id,sent_date,covered_by_warranty,cost,issue_description,created_by_id) VALUES (pg_temp.a('A-0007'),CURRENT_DATE,false,500,'x',pg_temp.e('elif.demir@itops.local'))$q$, 'OK',
   $q$SELECT fn_asset_total_maintenance_cost(pg_temp.a('A-0007')) = 350 + 600 + 500$q$);
SELECT pg_temp.t('[GRN] SENT iken returned_date olamaz', $q$INSERT INTO warranty_service_records(asset_id,sent_date,returned_date,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),CURRENT_DATE-5,CURRENT_DATE,'x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_wsr_returned_consistency');
SELECT pg_temp.t('[GRN] COMPLETED iken returned_date zorunlu', $q$INSERT INTO warranty_service_records(asset_id,sent_date,status,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),CURRENT_DATE,'COMPLETED','x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_wsr_returned_consistency');
SELECT pg_temp.t('[GRN] dönüş tarihi gönderimden önce olamaz', $q$INSERT INTO warranty_service_records(asset_id,sent_date,returned_date,status,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),CURRENT_DATE,CURRENT_DATE-1,'COMPLETED','x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_wsr_dates');
SELECT pg_temp.t('[GRN] negatif maliyet', $q$INSERT INTO warranty_service_records(asset_id,sent_date,cost,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),CURRENT_DATE,-1,'x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:ck_wsr_cost');
SELECT pg_temp.t('[GRN] başka cihazın talebine bağlanamaz', $q$INSERT INTO warranty_service_records(asset_id,ticket_id,sent_date,issue_description,created_by_id) VALUES (pg_temp.a('A-0002'),pg_temp.tk('Laptop ekranı titriyor'),CURRENT_DATE,'x',pg_temp.e('elif.demir@itops.local'))$q$, 'ERR:fk_wsr_ticket');
SELECT pg_temp.t('[GRN] garanti servis kaydı silinemez', $q$DELETE FROM warranty_service_records$q$, 'ERR:kayıt silinemez');

-- ====================================================================== BİLDİRİMLER
SELECT pg_temp.t('[BLD] aynı alıcıya aynı dedup_key', $q$INSERT INTO notifications(recipient_id,notification_type,title,dedup_key) SELECT recipient_id,'GENERAL','x',dedup_key FROM notifications WHERE dedup_key IS NOT NULL LIMIT 1$q$, 'ERR:uq_notifications_dedup');
SELECT pg_temp.t('[BLD] dedup_key NULL ise tekrar serbest', $q$INSERT INTO notifications(recipient_id,notification_type,title) SELECT pg_temp.u('elif.demir@itops.local'),'GENERAL','x' FROM generate_series(1,2)$q$, 'OK');
SELECT pg_temp.t('[BLD] is_read true ama read_at yok', $q$INSERT INTO notifications(recipient_id,notification_type,title,is_read) VALUES (pg_temp.u('elif.demir@itops.local'),'GENERAL','x',true)$q$, 'ERR:ck_notifications_read');
SELECT pg_temp.t('[BLD] geçersiz tür', $q$INSERT INTO notifications(recipient_id,notification_type,title) VALUES (pg_temp.u('elif.demir@itops.local'),'EMAIL','x')$q$, 'ERR:ck_notifications_type');
SELECT pg_temp.t('[BLD] geçersiz önem', $q$INSERT INTO notifications(recipient_id,notification_type,title,severity) VALUES (pg_temp.u('elif.demir@itops.local'),'GENERAL','x','URGENT')$q$, 'ERR:ck_notifications_severity');
SELECT pg_temp.t('[BLD] olmayan alıcı', $q$INSERT INTO notifications(recipient_id,notification_type,title) VALUES (99999,'GENERAL','x')$q$, 'ERR:fk_notifications_recipient');
SELECT pg_temp.t('[BLD] okundu işaretleme', $q$UPDATE notifications SET is_read=true, read_at=now() WHERE notification_id=(SELECT min(notification_id) FROM notifications)$q$, 'OK');
SELECT pg_temp.t('[BLD] zamanlı bildirimler idempotent (ikinci çalıştırma 0 üretir)', 'SELECT 1', 'OK', $q$SELECT fn_generate_due_notifications() = 0$q$);
SELECT pg_temp.t('[BLD] garanti 30 gün içinde -> CRITICAL, yeni üretilir', $q$UPDATE assets SET warranty_end_date = CURRENT_DATE + 25 WHERE asset_tag='A-0005'; SELECT fn_generate_due_notifications()$q$, 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM notifications WHERE dedup_key LIKE 'WARRANTY:'||pg_temp.a('A-0005')||':%:30' AND severity='CRITICAL')$q$);
SELECT pg_temp.t('[BLD] gecikmiş bakım bildirimi (A-0009) örnek veride var', 'SELECT 1', 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM notifications WHERE notification_type='MAINTENANCE_OVERDUE' AND asset_id=pg_temp.a('A-0009') AND severity='CRITICAL')$q$);
SELECT pg_temp.t('[BLD] yaklaşan bakım bildirimi (A-0010) örnek veride var', 'SELECT 1', 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM notifications WHERE notification_type='MAINTENANCE_UPCOMING' AND asset_id=pg_temp.a('A-0010'))$q$);
SELECT pg_temp.t('[BLD] bildirimler yalnızca ADMIN/IT_STAFF''a (zamanlı tür)', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM notifications n JOIN users u ON u.user_id=n.recipient_id WHERE n.notification_type IN ('WARRANTY_EXPIRING','MAINTENANCE_UPCOMING','MAINTENANCE_OVERDUE') AND u.role='EMPLOYEE')$q$);

-- ====================================================================== AUDIT LOG
SELECT pg_temp.t('[AUD] geçerli kayıt eklenir', $q$INSERT INTO audit_logs(actor_user_id,action,entity_type,entity_id,new_values) VALUES (pg_temp.u('ahmet.yilmaz@itops.local'),'CREATE','assets',1,'{"a":1}'::jsonb)$q$, 'OK');
SELECT pg_temp.t('[AUD] UPDATE yasak (sahip dahil)', $q$UPDATE audit_logs SET action='CREATE'$q$, 'ERR:append-only');
SELECT pg_temp.t('[AUD] DELETE yasak (sahip dahil)', $q$DELETE FROM audit_logs$q$, 'ERR:append-only');
SELECT pg_temp.t('[AUD] TRUNCATE yasak (sahip dahil)', $q$TRUNCATE audit_logs$q$, 'ERR:append-only');
SELECT pg_temp.t('[AUD] geçersiz eylem', $q$INSERT INTO audit_logs(action,entity_type) VALUES ('HACK','x')$q$, 'ERR:ck_audit_action');
SELECT pg_temp.t('[AUD] olmayan kullanıcı', $q$INSERT INTO audit_logs(actor_user_id,action,entity_type) VALUES (99999,'CREATE','x')$q$, 'ERR:fk_audit_actor');
SELECT pg_temp.t('[AUD] uygulama rolü (INSERT/SELECT yetkili) kayıt ekleyebilir', $q$
   CREATE ROLE tmp_itops_app NOLOGIN; GRANT SELECT, INSERT ON audit_logs TO tmp_itops_app;
   SET LOCAL ROLE tmp_itops_app; INSERT INTO audit_logs(action,entity_type) VALUES ('CREATE','x')$q$, 'OK');
SELECT pg_temp.t('[AUD] uygulama rolü kaydı DEĞİŞTİREMEZ (yetki yok)', $q$
   CREATE ROLE tmp_itops_app NOLOGIN; GRANT SELECT, INSERT ON audit_logs TO tmp_itops_app;
   SET LOCAL ROLE tmp_itops_app; UPDATE audit_logs SET action='CREATE'$q$, 'ERR:permission denied');
SELECT pg_temp.t('[AUD] uygulama rolü kaydı SİLEMEZ (yetki yok)', $q$
   CREATE ROLE tmp_itops_app NOLOGIN; GRANT SELECT, INSERT ON audit_logs TO tmp_itops_app;
   SET LOCAL ROLE tmp_itops_app; DELETE FROM audit_logs$q$, 'ERR:permission denied');

-- ====================================================================== FONKSİYONLAR
SELECT pg_temp.t('[FN] toplam bakım maliyeti: A-0001 = 1850', 'SELECT 1', 'OK', $q$SELECT fn_asset_total_maintenance_cost(pg_temp.a('A-0001')) = 1850$q$);
SELECT pg_temp.t('[FN] toplam bakım maliyeti: bakımsız cihaz = 0', 'SELECT 1', 'OK', $q$SELECT fn_asset_total_maintenance_cost(pg_temp.a('A-0012')) = 0$q$);
SELECT pg_temp.t('[FN] garanti kapsamlı servis maliyete eklenmez', 'SELECT 1', 'OK', $q$SELECT fn_asset_total_maintenance_cost(pg_temp.a('A-0005')) = 0$q$);
SELECT pg_temp.t('[FN] çözüm süresi: kapanan talep süre döner, açık talep NULL', 'SELECT 1', 'OK',
   $q$SELECT fn_ticket_resolution_time(pg_temp.tk('Laptop ekranı titriyor')) IS NOT NULL AND fn_ticket_resolution_time(pg_temp.tk('Yeni muhasebe yazılımı lisansı')) IS NULL$q$);

-- ====================================================================== VIEW'LAR
SELECT pg_temp.t('[VIEW] v_active_assignments = aktif zimmet sayısı', 'SELECT 1', 'OK',
   $q$SELECT (SELECT count(*) FROM v_active_assignments) = (SELECT count(*) FROM assignments WHERE returned_at IS NULL)$q$);
SELECT pg_temp.t('[VIEW] aktif zimmetli cihazlar yalnızca ASSIGNED/IN_MAINTENANCE/FAULTY', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM v_active_assignments WHERE asset_status NOT IN ('ASSIGNED','IN_MAINTENANCE','FAULTY'))$q$);
SELECT pg_temp.t('[VIEW] v_open_tickets yalnızca açık durumlar, kritik öncelik önde', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM v_open_tickets WHERE status IN ('RESOLVED','CLOSED')) AND (SELECT priority FROM v_open_tickets LIMIT 1)='CRITICAL'$q$);
SELECT pg_temp.t('[VIEW] v_warranty_status: A-0004 EXPIRING_SOON, A-0007 EXPIRED, A-0001 ACTIVE', 'SELECT 1', 'OK',
   $q$SELECT (SELECT warranty_state FROM v_warranty_status WHERE asset_tag='A-0004')='EXPIRING_SOON'
        AND (SELECT warranty_state FROM v_warranty_status WHERE asset_tag='A-0007')='EXPIRED'
        AND (SELECT warranty_state FROM v_warranty_status WHERE asset_tag='A-0001')='ACTIVE'
        AND NOT EXISTS (SELECT 1 FROM v_warranty_status WHERE asset_tag='A-0014')$q$);
SELECT pg_temp.t('[VIEW] departman dağılımı: toplam = emekli olmayan cihaz sayısı', 'SELECT 1', 'OK',
   $q$SELECT (SELECT sum(asset_count) FROM v_department_asset_distribution) = (SELECT count(*) FROM assets WHERE status<>'RETIRED')$q$);
SELECT pg_temp.t('[VIEW] dağılımda Atanmamış (UNASSIGNED) ve Ortak (SHARED) satırları var', 'SELECT 1', 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM v_department_asset_distribution WHERE department_name='Atanmamış' AND usage_type='UNASSIGNED')
        AND EXISTS (SELECT 1 FROM v_department_asset_distribution WHERE usage_type='SHARED')
        AND EXISTS (SELECT 1 FROM v_department_asset_distribution WHERE usage_type='PERSONAL')$q$);
SELECT pg_temp.t('[VIEW] güncel konum (bina/kat/oda ayrı): A-0007 Muhasebe, emekli cihaz listede yok', 'SELECT 1', 'OK',
   $q$SELECT (SELECT building||'/'||floor||'/'||room FROM v_asset_current_location WHERE asset_tag='A-0007')='Merkez Bina/1/Muhasebe'
        AND NOT EXISTS (SELECT 1 FROM v_asset_current_location WHERE asset_tag='A-0014')$q$);
SELECT pg_temp.t('[VIEW] bakım takvimi: A-0009 gecikmiş, A-0010 gecikmemiş', 'SELECT 1', 'OK',
   $q$SELECT (SELECT is_overdue FROM v_maintenance_schedule WHERE asset_tag='A-0009')
        AND NOT (SELECT is_overdue FROM v_maintenance_schedule WHERE asset_tag='A-0010')$q$);
SELECT pg_temp.t('[VIEW] periyodik bakım: monitör (periyotsuz) ve emekli listede yok', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM v_maintenance_due_by_interval WHERE asset_tag IN ('A-0011','A-0012','A-0014'))$q$);
SELECT pg_temp.t('[VIEW] periyodik bakım: A-0013 son bakım+90 gün', 'SELECT 1', 'OK',
   $q$SELECT (SELECT next_due_date FROM v_maintenance_due_by_interval WHERE asset_tag='A-0013') = CURRENT_DATE - 100 + 90$q$);
SELECT pg_temp.t('[VIEW] IT iş yükü: yalnızca IT_STAFF (ADMIN yok), sayılar doğru', 'SELECT 1', 'OK',
   $q$SELECT (SELECT count(*) FROM v_it_staff_workload)=2
        AND (SELECT active_tickets FROM v_it_staff_workload WHERE staff_name='Mehmet Kaya')=1
        AND (SELECT open_maintenance FROM v_it_staff_workload WHERE staff_name='Mehmet Kaya')=1$q$);
SELECT pg_temp.t('[VIEW] tekrarlayan arıza (HAVING): A-0001 var, tek arızalı A-0013 yok', 'SELECT 1', 'OK',
   $q$SELECT EXISTS (SELECT 1 FROM v_repeated_faults WHERE asset_tag='A-0001' AND fault_count=2)
        AND NOT EXISTS (SELECT 1 FROM v_repeated_faults WHERE asset_tag='A-0013')$q$);

-- ====================================================================== GENEL DEĞİŞMEZLER (örnek veri üzerinde)
SELECT pg_temp.t('[INV] tüm cihazlarda durum tutarlılık kuralları sağlanıyor', $q$DO $x$ DECLARE r RECORD; BEGIN FOR r IN SELECT asset_id FROM assets LOOP PERFORM fn_check_asset_consistency(r.asset_id); END LOOP; END $x$$q$, 'OK');
SELECT pg_temp.t('[INV] bir cihazın en fazla 1 aktif zimmeti', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM assignments WHERE returned_at IS NULL GROUP BY asset_id HAVING count(*)>1)$q$);
SELECT pg_temp.t('[INV] bir cihazın en fazla 1 açık bakımı', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM maintenance_records WHERE status IN ('IN_PROGRESS','WAITING') GROUP BY asset_id HAVING count(*)>1)$q$);
SELECT pg_temp.t('[INV] ortak (departmanlı) cihazların hiçbirinde aktif zimmet yok', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM assets a JOIN assignments s USING (asset_id) WHERE a.department_id IS NOT NULL AND s.returned_at IS NULL)$q$);
SELECT pg_temp.t('[INV] pasif çalışanların aktif zimmeti / ACTIVE hesabı yok', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM employees e JOIN assignments s USING (employee_id) WHERE NOT e.is_active AND s.returned_at IS NULL)
        AND NOT EXISTS (SELECT 1 FROM employees e JOIN users u USING (employee_id) WHERE NOT e.is_active AND u.account_status='ACTIVE')$q$);
SELECT pg_temp.t('[INV] taleplere/bakımlara atananların hepsi aktif IT_STAFF', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM (SELECT assigned_to_id FROM support_tickets UNION SELECT assigned_to_id FROM maintenance_records) x
        WHERE x.assigned_to_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM users u WHERE u.employee_id=x.assigned_to_id AND u.role='IT_STAFF' AND u.account_status='ACTIVE'))$q$);
SELECT pg_temp.t('[INV] her cihazın en fazla 1 güncel konumu', 'SELECT 1', 'OK',
   $q$SELECT NOT EXISTS (SELECT 1 FROM asset_location_history WHERE valid_to IS NULL GROUP BY asset_id HAVING count(*)>1)$q$);

\o
-- ====================================================================== SONUÇ
\echo
\echo '=== BAŞARISIZ TESTLER ==='
SELECT id, name, expect, outcome FROM test_results WHERE NOT passed ORDER BY id;
\echo '=== ÖZET ==='
SELECT substring(name from '^\[(\w+)\]') AS grup, count(*) AS toplam, count(*) FILTER (WHERE passed) AS gecen, count(*) FILTER (WHERE NOT passed) AS kalan
FROM test_results GROUP BY 1 ORDER BY 1;
SELECT count(*) AS toplam, count(*) FILTER (WHERE passed) AS gecen, count(*) FILTER (WHERE NOT passed) AS kalan FROM test_results;
\echo '=== VERİ DEĞİŞMEDİ MI? (testler geri alınmış olmalı) ==='
SELECT CASE WHEN count(*) = 0 THEN 'EVET: tüm sayılar başlangıçla aynı' ELSE 'HAYIR: ' || string_agg(b.t, ',') END AS sonuc
FROM baseline b WHERE b.n <> CASE b.t
  WHEN 'departments' THEN (SELECT count(*) FROM departments) WHEN 'employees' THEN (SELECT count(*) FROM employees)
  WHEN 'users' THEN (SELECT count(*) FROM users) WHEN 'assets' THEN (SELECT count(*) FROM assets)
  WHEN 'assignments' THEN (SELECT count(*) FROM assignments) WHEN 'tickets' THEN (SELECT count(*) FROM support_tickets)
  WHEN 'ticket_history' THEN (SELECT count(*) FROM ticket_status_history) WHEN 'maintenance' THEN (SELECT count(*) FROM maintenance_records)
  WHEN 'maint_history' THEN (SELECT count(*) FROM maintenance_status_history) WHEN 'notifications' THEN (SELECT count(*) FROM notifications)
  WHEN 'audit' THEN (SELECT count(*) FROM audit_logs) WHEN 'locations' THEN (SELECT count(*) FROM asset_location_history)
  WHEN 'faults' THEN (SELECT count(*) FROM fault_records) END;
