-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 06_sample_data.sql
-- Örnek (demo/test) veri. Boş, 01..05 dosyaları yüklenmiş bir veritabanında çalıştırılır.
-- TEK transaction: bir satırda hata olursa hiçbir şey yazılmaz.
-- Tüm tarihler CURRENT_DATE / now() göreceldir (veri her zaman "güncel" görünür).
-- Veri, trigger'ların işini de gösterir: zimmet -> durum ASSIGNED, bakım -> IN_MAINTENANCE,
-- talep durum geçmişi otomatik yazılır, bildirimler otomatik oluşur.
-- NOT: password_hash örnek bcrypt BİÇİMİNDE sabit bir metindir; gerçek bir parolanın özeti DEĞİLDİR.
--      Gerçek hash'ler final aşamasında Spring Security BCryptPasswordEncoder ile üretilecektir.
-- =====================================================================
BEGIN;

-- Yardımcı arama fonksiyonları (yalnızca bu oturumda var olur, pg_temp)
CREATE FUNCTION pg_temp.e(p_email TEXT) RETURNS INTEGER LANGUAGE sql AS
$$ SELECT employee_id FROM employees WHERE email = p_email $$;
CREATE FUNCTION pg_temp.a(p_tag TEXT) RETURNS INTEGER LANGUAGE sql AS
$$ SELECT asset_id FROM assets WHERE asset_tag = p_tag $$;
CREATE FUNCTION pg_temp.u(p_email TEXT) RETURNS INTEGER LANGUAGE sql AS
$$ SELECT u.user_id FROM users u JOIN employees e ON e.employee_id = u.employee_id WHERE e.email = p_email $$;

-- ---------------------------------------------------------------- departments
INSERT INTO departments (name, description) VALUES
    ('Bilgi Teknolojileri', 'BT altyapı ve destek'),
    ('Muhasebe',            'Mali işler'),
    ('İnsan Kaynakları',    'Personel işleri'),
    ('Satış',               'Satış ve pazarlama'),
    ('Üretim',              'Üretim hattı');

-- ---------------------------------------------------------------- employees
INSERT INTO employees (department_id, first_name, last_name, email, phone, job_title, hire_date) VALUES
    ((SELECT department_id FROM departments WHERE name='Bilgi Teknolojileri'), 'Ahmet',  'Yılmaz', 'ahmet.yilmaz@itops.local',  '0532 000 00 01', 'BT Müdürü',        CURRENT_DATE - 2500),
    ((SELECT department_id FROM departments WHERE name='Bilgi Teknolojileri'), 'Elif',   'Demir',  'elif.demir@itops.local',   '0532 000 00 02', 'Sistem Uzmanı',    CURRENT_DATE - 1500),
    ((SELECT department_id FROM departments WHERE name='Bilgi Teknolojileri'), 'Mehmet', 'Kaya',   'mehmet.kaya@itops.local',  '0532 000 00 03', 'Destek Uzmanı',    CURRENT_DATE - 900),
    ((SELECT department_id FROM departments WHERE name='Muhasebe'),            'Ayşe',   'Çelik',  'ayse.celik@itops.local',   '0532 000 00 04', 'Muhasebe Uzmanı',  CURRENT_DATE - 2000),
    ((SELECT department_id FROM departments WHERE name='Muhasebe'),            'Fatma',  'Şahin',  'fatma.sahin@itops.local',  '0532 000 00 05', 'Muhasebe Asistanı',CURRENT_DATE - 700),
    ((SELECT department_id FROM departments WHERE name='İnsan Kaynakları'),    'Zeynep', 'Aydın',  'zeynep.aydin@itops.local', '0532 000 00 06', 'İK Uzmanı',        CURRENT_DATE - 1200),
    ((SELECT department_id FROM departments WHERE name='Satış'),               'Can',    'Öztürk', 'can.ozturk@itops.local',   '0532 000 00 07', 'Satış Temsilcisi', CURRENT_DATE - 600),
    ((SELECT department_id FROM departments WHERE name='Satış'),               'Burak',  'Arslan', 'burak.arslan@itops.local', '0532 000 00 08', 'Satış Temsilcisi', CURRENT_DATE - 20),
    ((SELECT department_id FROM departments WHERE name='Üretim'),              'Hasan',  'Koç',    'hasan.koc@itops.local',    '0532 000 00 09', 'Üretim Şefi',      CURRENT_DATE - 3000),
    ((SELECT department_id FROM departments WHERE name='Üretim'),              'Selin',  'Yıldız', 'selin.yildiz@itops.local', '0532 000 00 10', 'Operatör',         CURRENT_DATE - 1800);

-- ---------------------------------------------------------------- users
INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at)
VALUES (pg_temp.e('ahmet.yilmaz@itops.local'),
        '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'ADMIN', 'ACTIVE', NULL, NULL);
INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at)
SELECT pg_temp.e(m.email), '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
       m.role, 'ACTIVE', pg_temp.u('ahmet.yilmaz@itops.local'), now() - INTERVAL '100 days'
FROM (VALUES ('elif.demir@itops.local','IT_STAFF'), ('mehmet.kaya@itops.local','IT_STAFF'),
             ('ayse.celik@itops.local','EMPLOYEE'), ('can.ozturk@itops.local','EMPLOYEE'),
             ('zeynep.aydin@itops.local','EMPLOYEE'), ('hasan.koc@itops.local','EMPLOYEE'),
             ('selin.yildiz@itops.local','EMPLOYEE')) AS m(email, role);
-- Onay bekleyen hesap (kayıt olmuş, Admin henüz onaylamamış)
INSERT INTO users (employee_id, password_hash, role, account_status)
VALUES (pg_temp.e('burak.arslan@itops.local'),
        '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'EMPLOYEE', 'PENDING');

-- ---------------------------------------------------------------- suppliers / purchases
INSERT INTO suppliers (name, contact_name, phone, email, address) VALUES
    ('Anadolu Bilişim Ltd.', 'Kerem Aksoy', '0212 111 11 11', 'satis@anadolubilisim.example', 'İstanbul'),
    ('Mega Teknoloji A.Ş.',  'Deniz Polat', '0312 222 22 22', 'info@megateknoloji.example',   'Ankara'),
    ('NetSistem Ticaret',    'Orhan Tekin', '0232 333 33 33', 'destek@netsistem.example',     'İzmir');

INSERT INTO purchases (supplier_id, invoice_number, purchase_date, notes, created_by_id) VALUES
    ((SELECT supplier_id FROM suppliers WHERE name='Anadolu Bilişim Ltd.'), 'INV-2025-0101', CURRENT_DATE - 400, 'Dizüstü bilgisayar alımı', pg_temp.e('ahmet.yilmaz@itops.local')),
    ((SELECT supplier_id FROM suppliers WHERE name='Mega Teknoloji A.Ş.'),  'MT-77812',      CURRENT_DATE - 500, 'Masaüstü ve monitör',        pg_temp.e('ahmet.yilmaz@itops.local')),
    ((SELECT supplier_id FROM suppliers WHERE name='NetSistem Ticaret'),    'NS-2025-045',   CURRENT_DATE - 300, 'Ağ ve sunucu altyapısı',     pg_temp.e('elif.demir@itops.local')),
    ((SELECT supplier_id FROM suppliers WHERE name='Mega Teknoloji A.Ş.'),  'MT-55120',      CURRENT_DATE - 900, 'Eski alım (yazıcı ve laptop)',pg_temp.e('ahmet.yilmaz@itops.local'));

-- ---------------------------------------------------------------- categories
INSERT INTO asset_categories (name, spec_type, maintenance_interval_days) VALUES
    ('Dizüstü Bilgisayar', 'COMPUTER', 365),
    ('Masaüstü Bilgisayar','COMPUTER', 365),
    ('Sunucu',             'COMPUTER',  90),
    ('Yazıcı',             'PRINTER',  180),
    ('Ağ Cihazı',          'NETWORK',  180),
    ('Monitör',            'MONITOR',  NULL);

-- ---------------------------------------------------------------- assets
-- (department_id dolu = ortak kullanım cihazı)
INSERT INTO assets (asset_tag, category_id, spec_type, department_id, purchase_id, brand, model, serial_number,
                    purchase_price, warranty_start_date, warranty_end_date, physical_condition)
SELECT v.tag, c.category_id, c.spec_type,
       (SELECT department_id FROM departments WHERE name = v.dept),
       (SELECT purchase_id FROM purchases WHERE invoice_number = v.inv),
       v.brand, v.model, v.serial, v.price,
       CURRENT_DATE - v.pdays, CURRENT_DATE + v.wend, v.cond
FROM (VALUES
 ('A-0001','Dizüstü Bilgisayar',NULL,'INV-2025-0101','Dell','Latitude 5440','SN-DL-0001', 38500, 400, 700,'GOOD'),
 ('A-0002','Dizüstü Bilgisayar',NULL,'INV-2025-0101','Lenovo','ThinkPad T14','SN-LN-0002', 36000, 400, 700,'GOOD'),
 ('A-0003','Dizüstü Bilgisayar',NULL,'INV-2025-0101','HP','ProBook 450','SN-HP-0003', 34000, 400, 700,'GOOD'),
 ('A-0004','Dizüstü Bilgisayar',NULL,'INV-2025-0101','Dell','Latitude 5440','SN-DL-0004', 38500, 400,  20,'NEW'),
 ('A-0005','Masaüstü Bilgisayar',NULL,'MT-77812','Dell','OptiPlex 7010','SN-DO-0005', 27000, 500, 230,'GOOD'),
 ('A-0006','Masaüstü Bilgisayar',NULL,'MT-77812','HP','EliteDesk 800','SN-HE-0006', 28500, 500, 230,'FAIR'),
 ('A-0007','Yazıcı','Muhasebe','MT-55120','HP','LaserJet Pro M404','SN-HL-0007', 9500, 900, -170,'FAIR'),
 ('A-0008','Yazıcı','Satış','MT-55120','Canon','i-SENSYS MF445','SN-CN-0008', 11000, 900, -170,'GOOD'),
 ('A-0009','Ağ Cihazı','Bilgi Teknolojileri','NS-2025-045','Cisco','Catalyst 2960','SN-CS-0009', 42000, 300, 800,'GOOD'),
 ('A-0010','Ağ Cihazı','Bilgi Teknolojileri','NS-2025-045','Fortinet','FortiGate 60F','SN-FG-0010', 55000, 300, 800,'GOOD'),
 ('A-0011','Monitör',NULL,'MT-77812','Dell','P2422H','SN-DM-0011', 6500, 500, 230,'GOOD'),
 ('A-0012','Monitör',NULL,'MT-77812','LG','27UL500','SN-LM-0012', 7200, 500, 230,'GOOD'),
 ('A-0013','Sunucu','Bilgi Teknolojileri','NS-2025-045','Dell','PowerEdge R450','SN-PE-0013', 185000, 300, 55,'GOOD'),
 ('A-0014','Dizüstü Bilgisayar',NULL,'MT-55120','Toshiba','Satellite Pro','SN-TS-0014', 18000, 900, -170,'POOR'),
 ('A-0015','Dizüstü Bilgisayar',NULL,'INV-2025-0101','Lenovo','ThinkPad E14','SN-LE-0015', 24000, 400, 700,'GOOD')
) AS v(tag, cat, dept, inv, brand, model, serial, price, pdays, wend, cond)
JOIN asset_categories c ON c.name = v.cat;

-- ---------------------------------------------------------------- teknik özellikler
INSERT INTO computer_specs (asset_id, computer_kind, cpu, ram_gb, storage_gb, storage_type, os_name, os_version) VALUES
    (pg_temp.a('A-0001'),'LAPTOP', 'Intel Core i7-1355U', 16, 512, 'NVME','Windows','11 Pro'),
    (pg_temp.a('A-0002'),'LAPTOP', 'Intel Core i5-1335U', 16, 512, 'SSD', 'Windows','11 Pro'),
    (pg_temp.a('A-0003'),'LAPTOP', 'Intel Core i5-1235U',  8, 256, 'SSD', 'Windows','11 Pro'),
    (pg_temp.a('A-0004'),'LAPTOP', 'Intel Core i7-1355U', 16, 512, 'NVME','Windows','11 Pro'),
    (pg_temp.a('A-0005'),'DESKTOP','Intel Core i5-12500', 16, 512, 'SSD', 'Windows','10 Pro'),
    (pg_temp.a('A-0006'),'DESKTOP','Intel Core i7-12700', 32,1000, 'NVME','Windows','10 Pro'),
    (pg_temp.a('A-0013'),'SERVER', 'Xeon Silver 4310',   128,4000, 'SSD', 'Ubuntu Server','22.04'),
    (pg_temp.a('A-0014'),'LAPTOP', 'Intel Core i3-8130U',  4, 500, 'HDD', 'Windows','10 Pro'),
    (pg_temp.a('A-0015'),'LAPTOP', 'Intel Core i5-1235U', 16, 512, 'SSD', 'Windows','11 Pro');
INSERT INTO printer_specs (asset_id, printer_type, is_color, is_duplex, ip_address) VALUES
    (pg_temp.a('A-0007'),'LASER',false,true,'10.0.2.50'),
    (pg_temp.a('A-0008'),'MULTIFUNCTION',true,true,'10.0.4.50');
INSERT INTO network_device_specs (asset_id, device_type, port_count, ip_address, mac_address, firmware_version) VALUES
    (pg_temp.a('A-0009'),'SWITCH',24,'10.0.0.2','00:1b:54:aa:bb:01','15.2(7)E'),
    (pg_temp.a('A-0010'),'FIREWALL',10,'10.0.0.1','00:09:0f:aa:bb:02','7.2.4');
INSERT INTO monitor_specs (asset_id, screen_size_inch, resolution, panel_type) VALUES
    (pg_temp.a('A-0011'),23.8,'1920x1080','IPS'),
    (pg_temp.a('A-0012'),27.0,'3840x2160','IPS');

-- ---------------------------------------------------------------- konum geçmişi
INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
SELECT a.asset_id, v.bld, v.flr, v.rm, now() - (v.days || ' days')::interval, pg_temp.e('elif.demir@itops.local'), v.note
FROM (VALUES
 ('A-0001','Merkez Bina','1','Muhasebe',            399,'İlk yerleşim'),
 ('A-0002','Merkez Bina','2','Satış',               399,'İlk yerleşim'),
 ('A-0003','Merkez Bina','Zemin','BT Odası',        399,'İlk yerleşim'),
 ('A-0004','BT Deposu',NULL,NULL,                   399,'Stokta'),
 ('A-0005','Merkez Bina','1','Muhasebe',            499,'İlk yerleşim'),
 ('A-0006','Merkez Bina','1','İnsan Kaynakları',    499,'İlk yerleşim'),
 ('A-0007','BT Deposu',NULL,NULL,                   899,'Depoya alındı'),
 ('A-0008','Merkez Bina','2','Satış',               899,'İlk yerleşim'),
 ('A-0009','Merkez Bina','Zemin','Sunucu Odası',    299,'Kuruldu'),
 ('A-0010','Merkez Bina','Zemin','Sunucu Odası',    299,'Kuruldu'),
 ('A-0011','Merkez Bina','1','Muhasebe',            499,'İlk yerleşim'),
 ('A-0012','BT Deposu',NULL,NULL,                   499,'Stokta'),
 ('A-0013','Merkez Bina','Zemin','Sunucu Odası',    299,'Kuruldu'),
 ('A-0014','BT Deposu',NULL,NULL,                   100,'İade sonrası depo'),
 ('A-0015','BT Deposu',NULL,'Arızalı rafı',           5,'Hasarlı iade')
) AS v(tag, bld, flr, rm, days, note) JOIN assets a ON a.asset_tag = v.tag;
-- A-0007: depo -> Muhasebe (konum değişikliği; eski kayıt otomatik kapanır)
INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
VALUES (pg_temp.a('A-0007'), 'Merkez Bina', '1', 'Muhasebe', now() - INTERVAL '850 days',
        pg_temp.e('elif.demir@itops.local'), 'Muhasebe ortak yazıcısı olarak yerleştirildi');

-- ---------------------------------------------------------------- zimmetler
-- Geçmiş (iade edilmiş) zimmetler: önce aktif açılır, sonra iade güncellenir (trigger durumu yönetir)
INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at) VALUES
    (pg_temp.a('A-0014'), pg_temp.e('selin.yildiz@itops.local'), pg_temp.e('elif.demir@itops.local'), now() - INTERVAL '800 days', 'GOOD', now() - INTERVAL '799 days'),
    (pg_temp.a('A-0003'), pg_temp.e('mehmet.kaya@itops.local'),  pg_temp.e('ahmet.yilmaz@itops.local'), now() - INTERVAL '399 days', 'NEW',  now() - INTERVAL '398 days'),
    (pg_temp.a('A-0015'), pg_temp.e('hasan.koc@itops.local'),    pg_temp.e('elif.demir@itops.local'), now() - INTERVAL '300 days', 'GOOD', now() - INTERVAL '299 days');

UPDATE assignments SET returned_at = now() - INTERVAL '100 days', returned_by_id = pg_temp.e('elif.demir@itops.local'),
       return_type = 'RETURN', return_condition = 'POOR'
 WHERE asset_id = pg_temp.a('A-0014') AND returned_at IS NULL;
UPDATE assignments SET returned_at = now() - INTERVAL '200 days', returned_by_id = pg_temp.e('elif.demir@itops.local'),
       return_type = 'TRANSFER', return_condition = 'GOOD'
 WHERE asset_id = pg_temp.a('A-0003') AND returned_at IS NULL;
UPDATE assignments SET returned_at = now() - INTERVAL '5 days', returned_by_id = pg_temp.e('elif.demir@itops.local'),
       return_type = 'RETURN', return_condition = 'DAMAGED',
       damage_description = 'Düşme sonucu ekran kırıldı, menteşe hasarlı'
 WHERE asset_id = pg_temp.a('A-0015') AND returned_at IS NULL;

-- Hasarlı iade cihazı AVAILABLE bırakır (kural); BT personeli hasarı görüp cihazı elle FAULTY yapar
UPDATE assets SET status = 'FAULTY' WHERE asset_tag = 'A-0015';

-- Eski cihaz emekliye ayrılır (silinmez); işten ayrılan çalışan pasife alınır (silinmez)
UPDATE assets SET status = 'RETIRED', notes = 'Ömrünü tamamladı, emekliye ayrıldı' WHERE asset_tag = 'A-0014';
UPDATE employees SET is_active = false WHERE email = 'selin.yildiz@itops.local';

-- Güncel (aktif) zimmetler
INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at)
SELECT pg_temp.a(v.tag), pg_temp.e(v.email), pg_temp.e('elif.demir@itops.local'),
       now() - (v.days || ' days')::interval, 'GOOD', now() - ((v.days - 1) || ' days')::interval
FROM (VALUES
 ('A-0001','ayse.celik@itops.local',   398),
 ('A-0002','can.ozturk@itops.local',   397),
 ('A-0003','elif.demir@itops.local',   199),
 ('A-0005','fatma.sahin@itops.local',  498),
 ('A-0006','zeynep.aydin@itops.local', 497),
 ('A-0011','ayse.celik@itops.local',   498)) AS v(tag, email, days);

-- ---------------------------------------------------------------- destek talepleri
-- Her talep OPEN açılır; durum geçmişi trigger ile yazılır.
INSERT INTO support_tickets (requester_id, asset_id, ticket_type, category, title, description, priority,
                             created_at, updated_at, updated_by_id) VALUES
 (pg_temp.e('ayse.celik@itops.local'),   pg_temp.a('A-0001'), 'INCIDENT','HARDWARE','Laptop ekranı titriyor','Ekran zaman zaman titriyor ve karanlık oluyor.','HIGH',     now() - INTERVAL '60 days', now() - INTERVAL '60 days', pg_temp.e('ayse.celik@itops.local')),
 (pg_temp.e('can.ozturk@itops.local'),   pg_temp.a('A-0002'), 'INCIDENT','SOFTWARE','VPN bağlanmıyor','Evden çalışırken VPN bağlantı hatası alıyorum.','MEDIUM',    now() - INTERVAL '30 days', now() - INTERVAL '30 days', pg_temp.e('can.ozturk@itops.local')),
 (pg_temp.e('zeynep.aydin@itops.local'), pg_temp.a('A-0006'), 'INCIDENT','HARDWARE','Masaüstü bilgisayar açılmıyor','Güç düğmesine basınca hiçbir tepki yok.','CRITICAL', now() - INTERVAL '4 days',  now() - INTERVAL '4 days',  pg_temp.e('zeynep.aydin@itops.local')),
 (pg_temp.e('fatma.sahin@itops.local'),  NULL,                'REQUEST', 'SOFTWARE','Yeni muhasebe yazılımı lisansı','Yeni ayrılan çalışan yerine lisans talebi.','LOW',          now() - INTERVAL '2 days',  now() - INTERVAL '2 days',  pg_temp.e('fatma.sahin@itops.local')),
 (pg_temp.e('hasan.koc@itops.local'),    pg_temp.a('A-0015'), 'INCIDENT','HARDWARE','Laptop düştü, ekran kırık','Taşırken düştü, ekran çatladı.','HIGH',                       now() - INTERVAL '6 days',  now() - INTERVAL '6 days',  pg_temp.e('hasan.koc@itops.local')),
 (pg_temp.e('ayse.celik@itops.local'),   pg_temp.a('A-0011'), 'REQUEST', 'HARDWARE','Monitör parlaklık ayarı','Parlaklık ayarı çok düşük kalıyor.','LOW',                       now() - INTERVAL '15 days', now() - INTERVAL '15 days', pg_temp.e('ayse.celik@itops.local'));

-- T1: tam yaşam döngüsü (OPEN -> IN_PROGRESS -> WAITING -> IN_PROGRESS -> RESOLVED -> CLOSED)
UPDATE support_tickets SET status='IN_PROGRESS', assigned_to_id=pg_temp.e('elif.demir@itops.local'),
       updated_at = now() - INTERVAL '59 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE title = 'Laptop ekranı titriyor';
UPDATE support_tickets SET status='WAITING', updated_at = now() - INTERVAL '55 days',
       updated_by_id = pg_temp.e('elif.demir@itops.local') WHERE title = 'Laptop ekranı titriyor';
UPDATE support_tickets SET status='IN_PROGRESS', updated_at = now() - INTERVAL '41 days',
       updated_by_id = pg_temp.e('elif.demir@itops.local') WHERE title = 'Laptop ekranı titriyor';
UPDATE support_tickets SET status='RESOLVED', resolution_note='Ekran paneli değiştirildi, test edildi.',
       updated_at = now() - INTERVAL '36 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE title = 'Laptop ekranı titriyor';
UPDATE support_tickets SET status='CLOSED', resolution_note='Ekran paneli değiştirildi, kullanıcı onayladı.',
       updated_at = now() - INTERVAL '35 days', updated_by_id = pg_temp.e('ayse.celik@itops.local')
 WHERE title = 'Laptop ekranı titriyor';
-- T2: çözüldü, kapatılmayı bekliyor
UPDATE support_tickets SET status='IN_PROGRESS', assigned_to_id=pg_temp.e('mehmet.kaya@itops.local'),
       updated_at = now() - INTERVAL '29 days', updated_by_id = pg_temp.e('mehmet.kaya@itops.local')
 WHERE title = 'VPN bağlanmıyor';
UPDATE support_tickets SET status='RESOLVED', resolution_note='VPN istemcisi yeniden kuruldu, sertifika yenilendi.',
       updated_at = now() - INTERVAL '28 days', updated_by_id = pg_temp.e('mehmet.kaya@itops.local')
 WHERE title = 'VPN bağlanmıyor';
-- T3: devam ediyor (kritik)
UPDATE support_tickets SET status='IN_PROGRESS', assigned_to_id=pg_temp.e('mehmet.kaya@itops.local'),
       updated_at = now() - INTERVAL '3 days', updated_by_id = pg_temp.e('mehmet.kaya@itops.local')
 WHERE title = 'Masaüstü bilgisayar açılmıyor';
-- T5: devam ediyor
UPDATE support_tickets SET status='IN_PROGRESS', assigned_to_id=pg_temp.e('elif.demir@itops.local'),
       updated_at = now() - INTERVAL '5 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE title = 'Laptop düştü, ekran kırık';
-- T6: açan kişi vazgeçti, doğrudan kapatıldı (OPEN -> CLOSED)
UPDATE support_tickets SET status='CLOSED', resolution_note='Kullanıcı ayarı kendisi düzeltti, talep iptal.',
       updated_at = now() - INTERVAL '14 days', updated_by_id = pg_temp.e('ayse.celik@itops.local')
 WHERE title = 'Monitör parlaklık ayarı';

INSERT INTO ticket_comments (ticket_id, author_id, body, created_at)
SELECT t.ticket_id, pg_temp.e(v.email), v.body, now() - (v.days || ' days')::interval
FROM (VALUES
 ('Laptop ekranı titriyor',        'elif.demir@itops.local',  'Cihazı aldım, panel arızası şüphesi var. Parça siparişi gerekecek.', 59),
 ('Laptop ekranı titriyor',        'ayse.celik@itops.local',  'Anladım, bekliyorum. Yedek cihaz var mı?',                           58),
 ('Laptop ekranı titriyor',        'elif.demir@itops.local',  'Parça geldi, değişim yapıldı.',                                      37),
 ('Masaüstü bilgisayar açılmıyor', 'mehmet.kaya@itops.local', 'Güç kaynağı test ediliyor, anakart da kontrol edilecek.',            3),
 ('Laptop düştü, ekran kırık',     'hasan.koc@itops.local',   'Cihazı BT deposuna teslim ettim.',                                   5)
) AS v(title, email, body, days) JOIN support_tickets t ON t.title = v.title;

-- ---------------------------------------------------------------- arıza kayıtları
INSERT INTO fault_records (asset_id, ticket_id, reported_by_id, severity, description, status, reported_at, updated_at)
SELECT a.asset_id, t.ticket_id, pg_temp.e(v.rep), v.sev, v.descr, 'OPEN', now() - (v.days || ' days')::interval,
       now() - (v.days || ' days')::interval
FROM (VALUES
 ('A-0001','Laptop ekranı titriyor',        'ayse.celik@itops.local',   'HIGH',    'Ekran paneli titreme', 60),
 ('A-0006','Masaüstü bilgisayar açılmıyor', 'zeynep.aydin@itops.local', 'CRITICAL','Cihaz hiç açılmıyor',   4),
 ('A-0015','Laptop düştü, ekran kırık',     'hasan.koc@itops.local',    'HIGH',    'Fiziksel hasar: kırık ekran', 6)
) AS v(tag, title, rep, sev, descr, days)
JOIN assets a ON a.asset_tag = v.tag JOIN support_tickets t ON t.title = v.title;
-- Bağımsız arıza kayıtları (talebe bağlı değil)
INSERT INTO fault_records (asset_id, reported_by_id, severity, description, reported_at, updated_at) VALUES
 (pg_temp.a('A-0001'), pg_temp.e('elif.demir@itops.local'), 'MEDIUM', 'Şarj girişinde temassızlık (rutin kontrolde fark edildi)', now() - INTERVAL '10 days', now() - INTERVAL '10 days'),
 (pg_temp.a('A-0013'), pg_temp.e('mehmet.kaya@itops.local'), 'LOW',   'Yedek güç kaynağı uyarı ledi yanıyor', now() - INTERVAL '25 days', now() - INTERVAL '25 days');
UPDATE fault_records SET status='RESOLVED', resolved_at = now() - INTERVAL '36 days',
       cause='Ekran paneli arızası', action_taken='Panel değiştirildi',
       resolution_note='Ekran paneli değiştirildi, sorun giderildi.', updated_at = now() - INTERVAL '36 days'
 WHERE asset_id = pg_temp.a('A-0001') AND ticket_id IS NOT NULL;
UPDATE fault_records SET status='INVESTIGATING', cause='Güç kaynağı şüpheli', updated_at = now() - INTERVAL '3 days'
 WHERE asset_id = pg_temp.a('A-0006');
UPDATE fault_records SET status='UNRESOLVED', resolved_at = now() - INTERVAL '20 days', action_taken='Uyarı kayıtları incelendi',
       resolution_note='Uyarı tekrarlamadı, kök neden bulunamadı; izlemeye alındı.', updated_at = now() - INTERVAL '20 days'
 WHERE asset_id = pg_temp.a('A-0013');

-- ---------------------------------------------------------------- bakım kayıtları
-- M1: A-0013 sunucu önleyici bakım (tamamlandı)
INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, assigned_to_id, description, created_at, updated_at, updated_by_id)
VALUES (pg_temp.a('A-0013'), 'PREVENTIVE', 'PLANNED', CURRENT_DATE - 100, pg_temp.e('elif.demir@itops.local'),
        'Çeyreklik önleyici bakım: toz temizliği, firmware kontrolü', now() - INTERVAL '110 days', now() - INTERVAL '110 days', pg_temp.e('elif.demir@itops.local'));
UPDATE maintenance_records SET status='IN_PROGRESS', started_date=CURRENT_DATE - 100, updated_at = now() - INTERVAL '100 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0013') AND status = 'PLANNED';
UPDATE maintenance_records SET status='COMPLETED', completed_date=CURRENT_DATE - 100, cost = 0, covered_by_warranty = true, updated_at = now() - INTERVAL '100 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0013') AND status = 'IN_PROGRESS';

-- M7: A-0007 yazıcı önleyici bakım (200 gün önce; 180 günlük periyodu aşmış)
INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, started_date, completed_date, cost, assigned_to_id, description, created_at, updated_at, updated_by_id)
VALUES (pg_temp.a('A-0007'), 'PREVENTIVE', 'COMPLETED', CURRENT_DATE - 200, CURRENT_DATE - 200, CURRENT_DATE - 200, 350, pg_temp.e('mehmet.kaya@itops.local'),
        'Fuser ve toner temizliği (sonradan girilen kayıt)', now() - INTERVAL '200 days', now() - INTERVAL '200 days', pg_temp.e('mehmet.kaya@itops.local'));

-- M2: A-0001 ekran onarımı (T1 + F1'e bağlı) - PLANNED -> IN_PROGRESS -> WAITING -> IN_PROGRESS -> COMPLETED
INSERT INTO maintenance_records (asset_id, ticket_id, fault_id, maintenance_type, status, scheduled_date, assigned_to_id, description, created_at, updated_at, updated_by_id)
SELECT pg_temp.a('A-0001'), t.ticket_id, f.fault_id, 'CORRECTIVE', 'PLANNED', CURRENT_DATE - 58, pg_temp.e('elif.demir@itops.local'),
       'Ekran paneli değişimi', now() - INTERVAL '58 days', now() - INTERVAL '58 days', pg_temp.e('elif.demir@itops.local')
FROM support_tickets t JOIN fault_records f ON f.ticket_id = t.ticket_id
WHERE t.title = 'Laptop ekranı titriyor';
UPDATE maintenance_records SET status='IN_PROGRESS', started_date=CURRENT_DATE - 57, updated_at = now() - INTERVAL '57 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0001') AND status='PLANNED';
UPDATE maintenance_records SET status='WAITING', updated_at = now() - INTERVAL '55 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0001') AND status='IN_PROGRESS';
UPDATE maintenance_records SET status='IN_PROGRESS', updated_at = now() - INTERVAL '41 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0001') AND status='WAITING';
UPDATE maintenance_records SET status='COMPLETED', completed_date=CURRENT_DATE - 36, cost=1850, parts_replaced='14" FHD ekran paneli',
       service_provider='Anadolu Bilişim Ltd.', updated_at = now() - INTERVAL '36 days', updated_by_id = pg_temp.e('elif.demir@itops.local')
 WHERE asset_id = pg_temp.a('A-0001') AND status='IN_PROGRESS';

-- M3: A-0006 onarım DEVAM EDİYOR (cihaz otomatik IN_MAINTENANCE olur; zimmet sürer)
INSERT INTO maintenance_records (asset_id, ticket_id, fault_id, maintenance_type, status, scheduled_date, started_date, assigned_to_id, description, created_at, updated_at, updated_by_id)
SELECT pg_temp.a('A-0006'), t.ticket_id, f.fault_id, 'CORRECTIVE', 'IN_PROGRESS', CURRENT_DATE - 3, CURRENT_DATE - 3, pg_temp.e('mehmet.kaya@itops.local'),
       'Güç kaynağı ve anakart testi', now() - INTERVAL '3 days', now() - INTERVAL '3 days', pg_temp.e('mehmet.kaya@itops.local')
FROM support_tickets t JOIN fault_records f ON f.ticket_id = t.ticket_id
WHERE t.title = 'Masaüstü bilgisayar açılmıyor';

-- M4: A-0015 (hasarlı, FAULTY) için planlı onarım
INSERT INTO maintenance_records (asset_id, ticket_id, fault_id, maintenance_type, status, scheduled_date, assigned_to_id, description, updated_by_id)
SELECT pg_temp.a('A-0015'), t.ticket_id, f.fault_id, 'CORRECTIVE', 'PLANNED', CURRENT_DATE + 2, pg_temp.e('elif.demir@itops.local'),
       'Ekran ve menteşe değişimi', pg_temp.e('elif.demir@itops.local')
FROM support_tickets t JOIN fault_records f ON f.ticket_id = t.ticket_id
WHERE t.title = 'Laptop düştü, ekran kırık';

-- M5 (gecikmiş) ve M6 (yaklaşan) önleyici bakım planları
INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, assigned_to_id, description, updated_by_id) VALUES
 (pg_temp.a('A-0009'), 'PREVENTIVE', 'PLANNED', CURRENT_DATE - 5, pg_temp.e('elif.demir@itops.local'), 'Switch firmware güncelleme ve port kontrolü', pg_temp.e('elif.demir@itops.local')),
 (pg_temp.a('A-0010'), 'PREVENTIVE', 'PLANNED', CURRENT_DATE + 5, pg_temp.e('mehmet.kaya@itops.local'), 'Güvenlik duvarı kural yedeği ve firmware kontrolü', pg_temp.e('mehmet.kaya@itops.local'));

-- ---------------------------------------------------------------- garanti servis kayıtları
INSERT INTO warranty_service_records (asset_id, supplier_id, sent_date, returned_date, status, covered_by_warranty, cost, issue_description, result_note, created_by_id) VALUES
 (pg_temp.a('A-0005'), (SELECT supplier_id FROM suppliers WHERE name='Mega Teknoloji A.Ş.'), CURRENT_DATE - 150, CURRENT_DATE - 140, 'COMPLETED', true, 0,
  'Sabit disk hata veriyor', 'Disk garanti kapsamında yenisiyle değiştirildi', pg_temp.e('elif.demir@itops.local')),
 (pg_temp.a('A-0012'), (SELECT supplier_id FROM suppliers WHERE name='Mega Teknoloji A.Ş.'), CURRENT_DATE - 20, NULL, 'SENT', true, NULL,
  'Ekranda ölü piksel kümesi', NULL, pg_temp.e('mehmet.kaya@itops.local')),
 (pg_temp.a('A-0007'), (SELECT supplier_id FROM suppliers WHERE name='Mega Teknoloji A.Ş.'), CURRENT_DATE - 120, CURRENT_DATE - 110, 'COMPLETED', false, 600,
  'Kağıt besleme ünitesi arızası (garanti bitmişti, ücretli servis)', 'Besleme rulosu değiştirildi', pg_temp.e('elif.demir@itops.local'));

-- ---------------------------------------------------------------- audit log (backend yazacak; örnekler)
INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, old_values, new_values, ip_address, created_at) VALUES
 (pg_temp.u('ahmet.yilmaz@itops.local'), 'LOGIN_SUCCESS', 'users', pg_temp.u('ahmet.yilmaz@itops.local'), NULL, NULL, '10.0.1.15', now() - INTERVAL '2 days'),
 (pg_temp.u('elif.demir@itops.local'), 'CREATE', 'assets', pg_temp.a('A-0004'), NULL,
    '{"asset_tag":"A-0004","status":"AVAILABLE"}'::jsonb, '10.0.1.21', now() - INTERVAL '399 days'),
 (pg_temp.u('elif.demir@itops.local'), 'ASSIGN', 'assets', pg_temp.a('A-0001'), '{"status":"AVAILABLE"}'::jsonb,
    '{"status":"ASSIGNED","employee":"ayse.celik@itops.local"}'::jsonb, '10.0.1.21', now() - INTERVAL '398 days'),
 (pg_temp.u('elif.demir@itops.local'), 'STATUS_CHANGE', 'assets', pg_temp.a('A-0014'), '{"status":"AVAILABLE"}'::jsonb,
    '{"status":"RETIRED"}'::jsonb, '10.0.1.21', now() - INTERVAL '99 days'),
 (NULL, 'LOGIN_FAILED', 'users', NULL, NULL, '{"email":"bilinmeyen@itops.local"}'::jsonb, '203.0.113.9', now() - INTERVAL '1 day');

-- ---------------------------------------------------------------- zamana bağlı bildirimler (garanti / bakım)
SELECT fn_generate_due_notifications();

COMMIT;
