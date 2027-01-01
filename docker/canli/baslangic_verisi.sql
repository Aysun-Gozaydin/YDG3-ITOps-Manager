-- Canlı ortamın başlangıç verisi. ELLE ve BİR KEZ çalıştırılır; Jenkins ve init.sh bunu çalıştırmaz.
-- Yükleme, yedek ve geri alma komutları: docs/DEPLOY_KARARLARI.md, "Başlangıç verisi".
--   * Giriş hesabı açmaz; yönetici hesabına ve parolasına dokunmaz.
--   * Hesap olmadığı için talepler ve bakımlar atanmamıştır (atanan kişi aktif bir BT hesabı olmalı, trigger kontrol eder).
--   * Denetim kaydı yazmaz: o tablo yalnızca gerçek kullanıcı işlemlerini gösterir.
--   * Tek transaction: bir satır hata verirse hiçbir şey yazılmaz. Cihaz varsa çalışmaz.
\set ON_ERROR_STOP on
BEGIN;

DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM assets) THEN RAISE EXCEPTION 'Veritabanında cihaz var; başlangıç verisi yüklenmedi'; END IF;
END $$;

CREATE FUNCTION pg_temp.e(p TEXT) RETURNS INTEGER LANGUAGE sql AS $$ SELECT employee_id FROM employees WHERE email = p || '@itops.local' $$;
CREATE FUNCTION pg_temp.a(p TEXT) RETURNS INTEGER LANGUAGE sql AS $$ SELECT asset_id FROM assets WHERE asset_tag = p $$;
CREATE FUNCTION pg_temp.d(p TEXT) RETURNS INTEGER LANGUAGE sql AS $$ SELECT department_id FROM departments WHERE name = p $$;
CREATE FUNCTION pg_temp.ago(days INTEGER) RETURNS TIMESTAMPTZ LANGUAGE sql AS $$ SELECT now() - make_interval(days => days) $$;

INSERT INTO departments (name, description)
SELECT v.n, v.d FROM (VALUES ('Bilgi Teknolojileri', 'BT altyapı ve destek'), ('İnsan Kaynakları', 'Personel işleri'),
    ('Muhasebe', 'Mali işler'), ('Satış', 'Satış ve pazarlama'), ('Lojistik', 'Depo ve sevkiyat')) AS v(n, d)
WHERE NOT EXISTS (SELECT 1 FROM departments x WHERE x.name = v.n);

INSERT INTO employees (department_id, first_name, last_name, email, phone, job_title, hire_date)
SELECT pg_temp.d(v.dept), v.fn, v.ln, v.mail || '@itops.local', v.phone, v.title, CURRENT_DATE - v.days
FROM (VALUES
    ('Bilgi Teknolojileri', 'Murat',  'Aksoy',   'murat.aksoy',   '0532 000 01 01', 'Sistem Uzmanı',       1900),
    ('Bilgi Teknolojileri', 'Gizem',  'Tunç',    'gizem.tunc',    '0532 000 01 02', 'Destek Uzmanı',        760),
    ('İnsan Kaynakları',    'Nihan',  'Erdoğan', 'nihan.erdogan', '0532 000 01 03', 'İK Uzmanı',           1300),
    ('Muhasebe',            'Tolga',  'Bilgin',  'tolga.bilgin',  '0532 000 01 04', 'Muhasebe Müdürü',     2400),
    ('Muhasebe',            'Sevgi',  'Kaplan',  'sevgi.kaplan',  '0532 000 01 05', 'Muhasebe Uzmanı',      900),
    ('Satış',               'Onur',   'Şimşek',  'onur.simsek',   '0532 000 01 06', 'Satış Müdürü',        1700),
    ('Satış',               'Pelin',  'Ateş',    'pelin.ates',    '0532 000 01 07', 'Satış Temsilcisi',     520),
    ('Satış',               'Kaan',   'Doğan',   'kaan.dogan',    '0532 000 01 08', 'Satış Temsilcisi',     240),
    ('Lojistik',            'Hülya',  'Yavuz',   'hulya.yavuz',   '0532 000 01 09', 'Depo Sorumlusu',      1500),
    ('Lojistik',            'Barış',  'Çetin',   'baris.cetin',   '0532 000 01 10', 'Sevkiyat Uzmanı',      430)
) AS v(dept, fn, ln, mail, phone, title, days);

INSERT INTO asset_categories (name, spec_type, maintenance_interval_days) VALUES
    ('Dizüstü Bilgisayar', 'COMPUTER', 365), ('Masaüstü Bilgisayar', 'COMPUTER', 365), ('Sunucu', 'COMPUTER', 90),
    ('Yazıcı', 'PRINTER', 180), ('Ağ Cihazı', 'NETWORK', 180), ('Monitör', 'MONITOR', NULL);

INSERT INTO suppliers (name, contact_name, phone, email, address) VALUES
    ('Anadolu Bilişim Ltd.', 'Kerem Aksoy', '0212 555 01 10', 'satis@anadolubilisim.local', 'İstanbul'),
    ('NetSistem Ticaret',    'Orhan Tekin', '0232 555 03 30', 'destek@netsistem.local',     'İzmir');

INSERT INTO purchases (supplier_id, invoice_number, purchase_date, notes, created_by_id)
SELECT (SELECT supplier_id FROM suppliers WHERE name = v.s), v.inv, CURRENT_DATE - v.days, v.note, pg_temp.e('murat.aksoy')
FROM (VALUES ('Anadolu Bilişim Ltd.', 'ANB-2025-118', 420, 'Dizüstü ve monitör alımı'),
             ('Anadolu Bilişim Ltd.', 'ANB-2024-067', 800, 'Masaüstü bilgisayar ve yazıcı alımı'),
             ('NetSistem Ticaret',    'NST-2025-042', 310, 'Sunucu ve ağ altyapısı')) AS v(s, inv, days, note);

-- Departmanı dolu olanlar ortak kullanım cihazıdır, kişiye zimmetlenmez.
INSERT INTO assets (asset_tag, category_id, spec_type, department_id, purchase_id, brand, model, serial_number,
                    purchase_price, warranty_start_date, warranty_end_date, physical_condition)
SELECT v.tag, c.category_id, c.spec_type, pg_temp.d(v.dept), p.purchase_id, v.brand, v.model, v.serial, v.price,
       p.purchase_date, p.purchase_date + v.warranty, v.cond
FROM (VALUES
    ('DZ-0001', 'Dizüstü Bilgisayar',  NULL,                  'ANB-2025-118', 'Lenovo',   'ThinkPad T14',      'PF4K2M01', 41500, 1095, 'GOOD'),
    ('DZ-0002', 'Dizüstü Bilgisayar',  NULL,                  'ANB-2025-118', 'Lenovo',   'ThinkPad T14',      'PF4K2M02', 41500, 1095, 'GOOD'),
    ('DZ-0003', 'Dizüstü Bilgisayar',  NULL,                  'ANB-2025-118', 'Dell',     'Latitude 5450',     '7HQX9T3',  39800, 1095, 'GOOD'),
    ('DZ-0004', 'Dizüstü Bilgisayar',  NULL,                  'ANB-2025-118', 'Dell',     'Latitude 5450',     '7HQX9T4',  39800, 1095, 'NEW'),
    ('DZ-0005', 'Dizüstü Bilgisayar',  NULL,                  'ANB-2025-118', 'HP',       'EliteBook 640',     '5CD4310K', 37200,  465, 'GOOD'),
    ('MS-0001', 'Masaüstü Bilgisayar', NULL,                  'ANB-2024-067', 'Dell',     'OptiPlex 7010',     '3JKL8M1',  27500, 1095, 'GOOD'),
    ('MS-0002', 'Masaüstü Bilgisayar', NULL,                  'ANB-2024-067', 'HP',       'EliteDesk 800',     '8CC3120P', 28900, 1095, 'FAIR'),
    ('MN-0001', 'Monitör',             NULL,                  'ANB-2025-118', 'Dell',     'P2422H',            'CN0D4P01',  6900, 1095, 'GOOD'),
    ('MN-0002', 'Monitör',             NULL,                  'ANB-2025-118', 'Dell',     'P2422H',            'CN0D4P02',  6900, 1095, 'GOOD'),
    ('MN-0003', 'Monitör',             NULL,                  'ANB-2025-118', 'LG',       '27UL500',           '404NTAB7',  7800, 1095, 'GOOD'),
    ('YZ-0001', 'Yazıcı',              'Muhasebe',            'ANB-2024-067', 'HP',       'LaserJet Pro M404', 'PHB8K112', 10400,  730, 'FAIR'),
    ('YZ-0002', 'Yazıcı',              'Lojistik',            'ANB-2024-067', 'Canon',    'i-SENSYS MF445',    'NTA20417', 11900,  730, 'GOOD'),
    ('SN-0001', 'Sunucu',              'Bilgi Teknolojileri', 'NST-2025-042', 'Dell',     'PowerEdge R450',    '9RT4XK2', 189000, 1095, 'GOOD'),
    ('AG-0001', 'Ağ Cihazı',           'Bilgi Teknolojileri', 'NST-2025-042', 'Cisco',    'Catalyst 9200L',    'FJC2710A', 58000, 1095, 'GOOD'),
    ('AG-0002', 'Ağ Cihazı',           'Bilgi Teknolojileri', 'NST-2025-042', 'Fortinet', 'FortiGate 60F',     'FGT60F22', 56000,  360, 'GOOD')
) AS v(tag, cat, dept, inv, brand, model, serial, price, warranty, cond)
JOIN asset_categories c ON c.name = v.cat JOIN purchases p ON p.invoice_number = v.inv;

INSERT INTO computer_specs (asset_id, computer_kind, cpu, ram_gb, storage_gb, storage_type, os_name, os_version)
SELECT pg_temp.a(v.tag), v.kind, v.cpu, v.ram, v.gb, v.st, v.os, v.ver
FROM (VALUES
    ('DZ-0001', 'LAPTOP',  'Intel Core Ultra 5 125U', 16,  512, 'NVME', 'Windows', '11 Pro'),
    ('DZ-0002', 'LAPTOP',  'Intel Core Ultra 5 125U', 16,  512, 'NVME', 'Windows', '11 Pro'),
    ('DZ-0003', 'LAPTOP',  'Intel Core i5-1345U',     16,  512, 'NVME', 'Windows', '11 Pro'),
    ('DZ-0004', 'LAPTOP',  'Intel Core i5-1345U',     16,  512, 'NVME', 'Windows', '11 Pro'),
    ('DZ-0005', 'LAPTOP',  'Intel Core i5-1335U',      8,  256, 'SSD',  'Windows', '11 Pro'),
    ('MS-0001', 'DESKTOP', 'Intel Core i5-12500',     16,  512, 'SSD',  'Windows', '11 Pro'),
    ('MS-0002', 'DESKTOP', 'Intel Core i7-12700',     32, 1000, 'NVME', 'Windows', '11 Pro'),
    ('SN-0001', 'SERVER',  'Xeon Silver 4310',       128, 4000, 'SSD',  'Ubuntu Server', '24.04')
) AS v(tag, kind, cpu, ram, gb, st, os, ver);

INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
SELECT a.asset_id, v.b, v.f, v.r, pg_temp.ago(300), pg_temp.e('murat.aksoy'), 'İlk yerleşim'
FROM (VALUES
    ('DZ-0001', 'Merkez Bina', '2', 'Satış'), ('DZ-0002', 'Merkez Bina', '2', 'Satış'), ('DZ-0003', 'Merkez Bina', '1', 'İnsan Kaynakları'),
    ('DZ-0004', 'BT Deposu', NULL, NULL), ('DZ-0005', 'BT Deposu', NULL, NULL), ('MS-0001', 'Merkez Bina', '1', 'Muhasebe'),
    ('MS-0002', 'Merkez Bina', '1', 'Muhasebe'), ('MN-0001', 'Merkez Bina', '1', 'Muhasebe'), ('MN-0002', 'Merkez Bina', '1', 'Muhasebe'),
    ('MN-0003', 'BT Deposu', NULL, NULL), ('YZ-0001', 'Merkez Bina', '1', 'Muhasebe'), ('YZ-0002', 'Lojistik Deposu', 'Zemin', 'Sevkiyat Ofisi'),
    ('SN-0001', 'Merkez Bina', 'Zemin', 'Sunucu Odası'), ('AG-0001', 'Merkez Bina', 'Zemin', 'Sunucu Odası'), ('AG-0002', 'Merkez Bina', 'Zemin', 'Sunucu Odası')
) AS v(tag, b, f, r) JOIN assets a ON a.asset_tag = v.tag;

-- Zimmetler: cihaz durumunu trigger günceller. DZ-0005 iade edilmiş bir geçmiş zimmettir.
INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at)
SELECT pg_temp.a(v.tag), pg_temp.e(v.who), pg_temp.e('gizem.tunc'), pg_temp.ago(v.days), 'GOOD', pg_temp.ago(v.days - 1)
FROM (VALUES ('DZ-0001', 'onur.simsek', 295), ('DZ-0002', 'pelin.ates', 290), ('DZ-0003', 'nihan.erdogan', 288), ('DZ-0005', 'kaan.dogan', 200),
             ('MS-0001', 'tolga.bilgin', 297), ('MS-0002', 'sevgi.kaplan', 296), ('MN-0001', 'tolga.bilgin', 297), ('MN-0002', 'sevgi.kaplan', 296)
) AS v(tag, who, days);
UPDATE assignments SET returned_at = pg_temp.ago(12), returned_by_id = pg_temp.e('gizem.tunc'), return_type = 'RETURN', return_condition = 'GOOD'
 WHERE asset_id = pg_temp.a('DZ-0005');

-- Talepler OPEN açılır; durum geçmişini trigger yazar.
INSERT INTO support_tickets (requester_id, asset_id, ticket_type, category, title, description, priority, created_at, updated_at, updated_by_id)
SELECT pg_temp.e(v.who), pg_temp.a(v.tag), v.type, v.cat, v.title, v.descr, v.pri, pg_temp.ago(v.days), pg_temp.ago(v.days), pg_temp.e(v.who)
FROM (VALUES
    ('onur.simsek',   'DZ-0001', 'INCIDENT', 'NETWORK',  'VPN bağlantısı sık kopuyor',            'Evden çalışırken bağlantı 10-15 dakikada bir düşüyor.', 'HIGH',   2),
    ('hulya.yavuz',   'YZ-0002', 'INCIDENT', 'HARDWARE', 'Sevkiyat yazıcısı kağıt sıkıştırıyor',  'Arka arkaya çıktı alınca kağıt sıkışıyor.',             'MEDIUM', 4),
    ('nihan.erdogan', NULL,      'REQUEST',  'SOFTWARE', 'Bordro programı için erişim isteği',    'Yeni dönem için kullanıcı tanımlanması gerekiyor.',     'LOW',    1),
    ('sevgi.kaplan',  'MS-0002', 'INCIDENT', 'HARDWARE', 'Bilgisayar açılırken uzun süre bekliyor','Açılış yaklaşık 10 dakika sürüyor.',                   'MEDIUM', 45),
    ('pelin.ates',    'DZ-0002', 'INCIDENT', 'SOFTWARE', 'E-posta eşitlenmiyor',                  'Telefona gelen e-postalar bilgisayarda görünmüyor.',    'MEDIUM', 3),
    ('tolga.bilgin',  'YZ-0001', 'REQUEST',  'HARDWARE', 'Muhasebe yazıcısına toner isteği',      'Toner uyarısı veriyor.',                                'LOW',    30)
) AS v(who, tag, type, cat, title, descr, pri, days);
-- "İşlemde" ve "Çözüldü" durumları atanmış BT personeli ister; hesap açılmadığı için talepler yalnızca açık veya kapalıdır.
UPDATE support_tickets t SET status = 'CLOSED', resolution_note = v.note, updated_at = pg_temp.ago(v.days), updated_by_id = pg_temp.e('gizem.tunc')
FROM (VALUES ('Bilgisayar açılırken uzun süre bekliyor', 'Başlangıç uygulamaları azaltıldı, kullanıcı açılışın normale döndüğünü onayladı.', 43),
             ('Muhasebe yazıcısına toner isteği', 'Toner değiştirildi, çıktı kontrol edildi.', 29)) AS v(title, note, days) WHERE t.title = v.title;

INSERT INTO fault_records (asset_id, ticket_id, reported_by_id, severity, description, reported_at, updated_at)
SELECT t.asset_id, t.ticket_id, t.requester_id, 'MEDIUM', 'Kağıt besleme ünitesinde sıkışma', t.created_at, t.created_at
FROM support_tickets t WHERE t.title = 'Sevkiyat yazıcısı kağıt sıkıştırıyor';

INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, started_date, completed_date, cost, description, created_at, updated_at, updated_by_id)
SELECT pg_temp.a(v.tag), 'PREVENTIVE', v.st, CURRENT_DATE + v.d, CASE WHEN v.st = 'COMPLETED' THEN CURRENT_DATE + v.d END,
       CASE WHEN v.st = 'COMPLETED' THEN CURRENT_DATE + v.d END, v.cost, v.descr, pg_temp.ago(v.created), pg_temp.ago(v.created), pg_temp.e('murat.aksoy')
FROM (VALUES
    ('SN-0001', 'COMPLETED', -60, 1500, 'Çeyreklik bakım: toz temizliği, disk ve yedek güç kontrolü', 60),
    ('YZ-0001', 'COMPLETED', -90,  850, 'Fuser temizliği ve besleme rulosu değişimi', 90),
    ('SN-0001', 'PLANNED',    30, NULL, 'Çeyreklik bakım: toz temizliği, disk ve yedek güç kontrolü', 5),
    ('AG-0002', 'PLANNED',    10, NULL, 'Güvenlik duvarı yazılım güncellemesi ve kural yedeği', 3)
) AS v(tag, st, d, cost, descr, created);

SET CONSTRAINTS ALL IMMEDIATE;
COMMIT;
