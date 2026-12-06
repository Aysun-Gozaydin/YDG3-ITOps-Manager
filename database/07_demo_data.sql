-- =====================================================================
-- ITOps Manager | 07_demo_data.sql | Sunum (demo) verisi
--
-- NE YAPAR: Mevcut veriye DOKUNMADAN, son 12 aya yayılmış gerçekçi bir kurum verisi EKLER:
--   ~50 çalışan (3'ü BT personeli), ~134 cihaz, ~145 destek talebi, zimmet/iade/devir geçmişi,
--   arıza kayıtları (tekrarlayan arızalı cihazlar dahil), bakımlar (geciken ve yaklaşan dahil),
--   garanti servis kayıtları, konum geçmişi, garantisi yaklaşan/biten cihazlar.
--
-- NASIL ÇALIŞIR (hocaya anlatım):
--   * Trigger'lar KAPATILMAZ. Her olay, gerçek uygulamanın yaptığı SQL ile ve tarih sırasıyla
--     üretilir (zimmet INSERT -> trigger cihazı ASSIGNED yapar, iade UPDATE -> AVAILABLE ...).
--   * Geçmiş tarihli iade: fn_return_asset ile AYNI UPDATE yapılır, yalnızca returned_at
--     now() yerine geçmiş bir tarihtir (fonksiyon her zaman now() yazdığı için doğrudan UPDATE).
--   * Talep/bakım durum geçmişini trigger'lar yazar; geçmiş tarih, açıkça verilen
--     created_at / updated_at değerlerinden alınır (fn_set_updated_at açık değere dokunmaz).
--   * Cihaz değişmezleri (I1-I5) ertelenmiş constraint trigger'lardır; betik sonunda
--     SET CONSTRAINTS ALL IMMEDIATE ile COMMIT'ten önce denetlenir.
--   * Trigger'ların ürettiği bildirimler sonradan olay tarihine çekilir ve "okundu" yapılır
--     (son 3 günün bildirimleri okunmamış kalır). Yalnızca bu betiğin eklediği bildirimler değişir.
--   * audit_logs'a yazılmaz: denetim kaydı yalnızca gerçek kullanıcı işlemlerini gösterir.
--
-- GÜVENLİK: Parola veya parola özeti bu dosyada YOKTUR. Demo hesapların bcrypt özeti
--   çalıştırma anında psql değişkeni olarak verilir (PasswordHashTool ile üretilir):
--     psql -d iots_manager -v demo_hash="$DEMO_PW_HASH" -f database/07_demo_data.sql
--   Kuru deneme (transaction açık kalır, ardından ROLLBACK yapılır):
--     psql ... -v demo_hash=... -v dry_run=1 -f database/07_demo_data.sql
--
-- TEKRAR ÇALIŞTIRILABİLİR: demo çalışanları (@demo.itops.local) zaten varsa hiçbir şey eklemez.
-- Tarihler çalıştırma gününe görecelidir. setseed rastgeleliği sabitler; ancak bazı seçimler kayıt
-- id'lerine bağlı olduğundan farklı veritabanlarında satır sayıları birkaç adet farklı olabilir.
-- =====================================================================
\set ON_ERROR_STOP on
\if :{?demo_hash}
\else
    \echo 'HATA: demo_hash verilmedi. Örnek: psql -v demo_hash="$DEMO_PW_HASH" -f database/07_demo_data.sql'
    \quit
\endif

BEGIN;
SELECT set_config('demo.pw_hash', :'demo_hash', true) IS NOT NULL AS demo_hash_alindi;
SELECT setseed(0.2026);

-- ---------------------------------------------------------------------
-- Yardımcı fonksiyonlar (pg_temp: yalnızca bu oturumda vardır, şemaya eklenmez)
-- ---------------------------------------------------------------------
-- a ile b arasında (dahil) rastgele tam sayı
CREATE OR REPLACE FUNCTION pg_temp.rnd(a INTEGER, b INTEGER) RETURNS INTEGER LANGUAGE sql AS
$$ SELECT a + floor(random() * (b - a + 1))::INTEGER $$;

-- Diziden rastgele bir eleman
CREATE OR REPLACE FUNCTION pg_temp.pick(arr TEXT[]) RETURNS TEXT LANGUAGE sql AS
$$ SELECT arr[1 + floor(random() * array_length(arr, 1))::INTEGER] $$;

-- Verilen günün mesai saatlerinde (08:30-17:30) rastgele bir an; gelecekteyse şimdiden 1 saat öncesi
CREATE OR REPLACE FUNCTION pg_temp.work_ts(d TIMESTAMPTZ) RETURNS TIMESTAMPTZ LANGUAGE sql AS
$$ SELECT LEAST(date_trunc('day', d) + INTERVAL '8 hours 30 minutes' + random() * INTERVAL '9 hours',
                now() - INTERVAL '1 hour') $$;

-- Türkçe adı e-posta için ASCII küçük harfe çevirir (lower() Türkçe locale'de 'I' -> 'ı' yapabilir)
CREATE OR REPLACE FUNCTION pg_temp.ascii_lower(s TEXT) RETURNS TEXT LANGUAGE sql AS
$$ SELECT translate(s, 'ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZçğıöşü', 'abccdefgghiijklmnooprsstuuvyzcgiosu') $$;

-- "a|b|c" biçimindeki metnin n. parçası
CREATE OR REPLACE FUNCTION pg_temp.part(s TEXT, n INTEGER) RETURNS TEXT LANGUAGE sql AS
$$ SELECT split_part(s, '|', n) $$;

-- Tablo satır sayıları (betik başında ve sonunda karşılaştırmak için)
CREATE OR REPLACE FUNCTION pg_temp.row_counts() RETURNS TABLE (table_name TEXT, row_count BIGINT) LANGUAGE plpgsql AS $$
DECLARE t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY['departments','employees','users','suppliers','purchases','asset_categories',
        'assets','computer_specs','printer_specs','network_device_specs','monitor_specs',
        'asset_location_history','assignments','support_tickets','ticket_comments','ticket_status_history',
        'fault_records','maintenance_records','maintenance_status_history','warranty_service_records',
        'notifications','audit_logs'] LOOP
        table_name := t;
        EXECUTE format('SELECT count(*) FROM %I', t) INTO row_count;
        RETURN NEXT;
    END LOOP;
END $$;

DROP TABLE IF EXISTS demo_counts_before;
CREATE TEMP TABLE demo_counts_before ON COMMIT DROP AS SELECT * FROM pg_temp.row_counts();


-- =====================================================================
-- ANA BLOK
-- =====================================================================
DO $demo$
DECLARE
    v_hash        TEXT := current_setting('demo.pw_hash');
    v_now         TIMESTAMPTZ := now();
    v_first_notif BIGINT;
    v_admin_user  INTEGER;      -- hesapları onaylayan mevcut ADMIN (yoksa NULL)
    v_admin_emp   INTEGER;      -- satın alma / konum işlemlerini yapan kişi
    v_it          INTEGER[];    -- aktif BT personeli (mevcut + demo)
    v_emps        INTEGER[];    -- demo çalışanları (BT hariç)
    v_final_pool  INTEGER[];    -- sonunda cihazı olacak çalışanlar
    v_leavers     INTEGER[];    -- sonunda işten ayrılacak (pasif) çalışanlar
    r             RECORD;
    a             RECORD;
    i             INTEGER;
    k             INTEGER;
    n             INTEGER;
    v_id          INTEGER;
    v_emp         INTEGER;
    v_itp         INTEGER;
    v_t           TIMESTAMPTZ;
    v_t2          TIMESTAMPTZ;
    v_end         TIMESTAMPTZ;
    v_d           DATE;
    v_txt         TEXT;
    v_note        TEXT;
    v_cond        TEXT;
    v_status      TEXT;
    v_prio        TEXT;
    v_cost        NUMERIC;
    v_cov         BOOLEAN;
    v_stop        INTEGER;      -- talebin ulaşacağı son aşama: 1 OPEN, 2 IN_PROGRESS, 3 WAITING, 4 RESOLVED, 5 CLOSED

    -- Ad / soyad listeleri (mevcut örnek verideki adlarla çakışmaz)
    c_first TEXT[] := ARRAY['Deniz','Emre','Gizem','Kerem','Merve','Onur','Pınar','Serkan','Tuğba','Umut',
        'Volkan','Yasemin','Barış','Cansu','Doğan','Ebru','Furkan','Gamze','Halil','İrem','Kaan','Leyla',
        'Murat','Nazlı','Oğuz','Özge','Recep','Seda','Şule','Tolga','Ufuk','Ümran','Yusuf','Zehra','Arda',
        'Büşra','Cem','Derya','Eren','Filiz','Gökhan','Hande','İlker','Kübra','Levent','Melike','Necati',
        'Sevgi','Taner','Yeliz'];
    c_last TEXT[] := ARRAY['Kurt','Aksoy','Güneş','Erdoğan','Toprak','Bulut','Özdemir','Karaca','Avcı','Kılıç',
        'Doğru','Ünal','Tekin','Polat','Korkmaz','Çetin','Kaplan','Acar','Uçar','Sarı','Bozkurt','Yavuz',
        'Tan','Keskin','Ateş','Şen','Işık','Durmaz','Turan','Altun','Aslan','Er','Güler','Kara','Erdem',
        'Coşkun','Sönmez','Yücel','Taş','Gül','Yaman','Duman','Bayram','Soylu','Akın','Baysal','Ekinci',
        'Oral','Uysal','Karakaya'];
BEGIN
    -- -----------------------------------------------------------------
    -- 0. Ön kontroller
    -- -----------------------------------------------------------------
    IF EXISTS (SELECT 1 FROM employees WHERE email LIKE '%@demo.itops.local') THEN
        RAISE NOTICE 'Demo verisi zaten yüklü (@demo.itops.local çalışanları var). Hiçbir şey eklenmedi.';
        RETURN;
    END IF;
    IF v_hash !~ '^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$' THEN
        RAISE EXCEPTION 'demo_hash geçerli bir bcrypt özeti değil (PasswordHashTool çıktısını verin)';
    END IF;
    SELECT coalesce(max(notification_id), 0) INTO v_first_notif FROM notifications;
    SELECT u.user_id, u.employee_id INTO v_admin_user, v_admin_emp
      FROM users u JOIN employees e ON e.employee_id = u.employee_id
     WHERE u.role = 'ADMIN' AND u.account_status = 'ACTIVE' AND e.is_active
     ORDER BY u.user_id LIMIT 1;

    -- -----------------------------------------------------------------
    -- 1. Departmanlar, tedarikçiler, kategoriler (eksik olanlar eklenir; var olana dokunulmaz)
    -- -----------------------------------------------------------------
    INSERT INTO departments (name, description, created_at) VALUES
        ('Bilgi Teknolojileri', 'BT altyapı ve destek', v_now - INTERVAL '6 years'),
        ('Muhasebe',            'Mali işler',           v_now - INTERVAL '6 years'),
        ('İnsan Kaynakları',    'Personel işleri',      v_now - INTERVAL '6 years'),
        ('Satış',               'Satış ve pazarlama',   v_now - INTERVAL '6 years'),
        ('Üretim',              'Üretim hattı',         v_now - INTERVAL '6 years'),
        ('Pazarlama',           'Marka ve dijital pazarlama', v_now - INTERVAL '5 years'),
        ('Lojistik',            'Sevkiyat ve depo',     v_now - INTERVAL '5 years'),
        ('Ar-Ge',               'Ürün geliştirme',      v_now - INTERVAL '4 years'),
        ('Müşteri Hizmetleri',  'Çağrı merkezi ve satış sonrası', v_now - INTERVAL '4 years'),
        ('Yönetim',             'Genel müdürlük',       v_now - INTERVAL '6 years')
    ON CONFLICT (name) DO NOTHING;

    INSERT INTO suppliers (name, contact_name, phone, email, address, created_at) VALUES
        ('Anadolu Bilişim Ltd.',      'Kerem Aksoy',  '0212 111 11 11', 'satis@anadolubilisim.example', 'İstanbul', v_now - INTERVAL '5 years'),
        ('Mega Teknoloji A.Ş.',       'Deniz Polat',  '0312 222 22 22', 'info@megateknoloji.example',   'Ankara',   v_now - INTERVAL '5 years'),
        ('NetSistem Ticaret',         'Orhan Tekin',  '0232 333 33 33', 'destek@netsistem.example',     'İzmir',    v_now - INTERVAL '5 years'),
        ('Ege Bilgisayar San. Tic.',  'Sinem Uslu',   '0232 444 44 44', 'satis@egebilgisayar.example',  'İzmir',    v_now - INTERVAL '3 years'),
        ('Bilge Teknik Servis Ltd.',  'Hakan Ercan',  '0216 555 55 55', 'servis@bilgeteknik.example',   'İstanbul', v_now - INTERVAL '3 years'),
        ('Marmara Ofis Sistemleri',   'Gül Demirel',  '0224 666 66 66', 'info@marmaraofis.example',     'Bursa',    v_now - INTERVAL '2 years')
    ON CONFLICT (name) DO NOTHING;

    INSERT INTO asset_categories (name, spec_type, maintenance_interval_days) VALUES
        ('Dizüstü Bilgisayar',  'COMPUTER', 365),
        ('Masaüstü Bilgisayar', 'COMPUTER', 365),
        ('Sunucu',              'COMPUTER',  90),
        ('Yazıcı',              'PRINTER',  180),
        ('Ağ Cihazı',           'NETWORK',  180),
        ('Monitör',             'MONITOR',  NULL),
        ('Projeksiyon Cihazı',  'NONE',     365)
    ON CONFLICT (name) DO NOTHING;

    -- -----------------------------------------------------------------
    -- 2. Çalışanlar ve hesaplar (50 kişi: 3 BT personeli + 47 çalışan)
    -- -----------------------------------------------------------------
    CREATE TEMP TABLE demo_dept_plan (dept TEXT, cnt INTEGER, titles TEXT[], building TEXT, floor TEXT, room TEXT)
        ON COMMIT DROP;
    INSERT INTO demo_dept_plan VALUES
        ('Bilgi Teknolojileri', 3, ARRAY['Destek Uzmanı','Sistem Yöneticisi','Ağ Uzmanı'], 'Merkez Bina', '3', 'BT Ofisi'),
        ('Muhasebe',            5, ARRAY['Muhasebe Uzmanı','Muhasebe Asistanı','Mali İşler Şefi'], 'Merkez Bina', '2', 'Muhasebe'),
        ('İnsan Kaynakları',    4, ARRAY['İK Uzmanı','İşe Alım Uzmanı','Bordro Uzmanı'], 'Merkez Bina', '2', 'İnsan Kaynakları'),
        ('Satış',               8, ARRAY['Satış Temsilcisi','Bölge Satış Müdürü','Satış Destek Uzmanı'], 'Merkez Bina', '1', 'Satış'),
        ('Üretim',              8, ARRAY['Üretim Mühendisi','Vardiya Amiri','Kalite Kontrol Uzmanı','Planlama Uzmanı'], 'Fabrika Binası', 'Zemin', 'Üretim Ofisi'),
        ('Pazarlama',           5, ARRAY['Pazarlama Uzmanı','Grafik Tasarımcı','Dijital Pazarlama Uzmanı'], 'Merkez Bina', '1', 'Pazarlama'),
        ('Lojistik',            5, ARRAY['Lojistik Uzmanı','Depo Sorumlusu','Sevkiyat Planlama Uzmanı'], 'Depo Binası', 'Zemin', 'Lojistik Ofisi'),
        ('Ar-Ge',               6, ARRAY['Ar-Ge Mühendisi','Yazılım Geliştirici','Test Mühendisi'], 'Ar-Ge Binası', '1', 'Ar-Ge Ofisi'),
        ('Müşteri Hizmetleri',  4, ARRAY['Müşteri Temsilcisi','Çağrı Merkezi Sorumlusu'], 'Merkez Bina', 'Zemin', 'Çağrı Merkezi'),
        ('Yönetim',             2, ARRAY['Genel Müdür Yardımcısı','Yönetici Asistanı'], 'Merkez Bina', '4', 'Genel Müdürlük');

    i := 0;
    FOR r IN SELECT p.*, d.department_id FROM demo_dept_plan p JOIN departments d ON d.name = p.dept
             ORDER BY (p.dept <> 'Bilgi Teknolojileri'), p.dept LOOP
        FOR k IN 1..r.cnt LOOP
            i := i + 1;
            v_d := current_date - pg_temp.rnd(250, 4200);              -- işe giriş tarihi
            IF r.dept = 'Bilgi Teknolojileri' THEN v_d := current_date - pg_temp.rnd(900, 2500); END IF;
            INSERT INTO employees (department_id, first_name, last_name, email, phone, job_title,
                                   hire_date, created_at, updated_at)
            VALUES (r.department_id, c_first[i], c_last[i],
                    pg_temp.ascii_lower(c_first[i]) || '.' || pg_temp.ascii_lower(c_last[i]) || '@demo.itops.local',
                    '0532 ' || lpad((100 + i)::TEXT, 3, '0') || ' ' || lpad(pg_temp.rnd(10, 99)::TEXT, 2, '0')
                        || ' ' || lpad(pg_temp.rnd(10, 99)::TEXT, 2, '0'),
                    r.titles[1 + (k - 1) % array_length(r.titles, 1)],
                    v_d, v_d::TIMESTAMPTZ + INTERVAL '9 hours', v_d::TIMESTAMPTZ + INTERVAL '9 hours')
            RETURNING employee_id INTO v_id;

            -- Admin'in açtığı hesap: ACTIVE, onaylayan mevcut ADMIN (ADMIN yoksa onay alanları boş)
            INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at,
                               created_at, updated_at)
            VALUES (v_id, v_hash,
                    CASE WHEN r.dept = 'Bilgi Teknolojileri' THEN 'IT_STAFF' ELSE 'EMPLOYEE' END, 'ACTIVE',
                    v_admin_user,
                    CASE WHEN v_admin_user IS NULL THEN NULL ELSE v_d::TIMESTAMPTZ + INTERVAL '10 hours' END,
                    v_d::TIMESTAMPTZ + INTERVAL '9 hours', v_d::TIMESTAMPTZ + INTERVAL '10 hours');
        END LOOP;
    END LOOP;

    SELECT array_agg(u.employee_id ORDER BY u.employee_id) INTO v_it
      FROM users u JOIN employees e ON e.employee_id = u.employee_id
     WHERE u.role = 'IT_STAFF' AND u.account_status = 'ACTIVE' AND e.is_active;
    SELECT array_agg(e.employee_id ORDER BY e.employee_id) INTO v_emps
      FROM employees e JOIN users u ON u.employee_id = e.employee_id
     WHERE e.email LIKE '%@demo.itops.local' AND u.role = 'EMPLOYEE';
    IF v_admin_emp IS NULL THEN v_admin_emp := v_it[array_length(v_it, 1)]; END IF;

    -- Sonunda işten ayrılacak 4 kişi; kalanlar "son zimmet" havuzu (karışık sırada)
    v_leavers := v_emps[5:5] || v_emps[17:17] || v_emps[29:29] || v_emps[41:41];
    SELECT array_agg(x ORDER BY random()) INTO v_final_pool FROM unnest(v_emps) x WHERE x <> ALL (v_leavers);

    -- -----------------------------------------------------------------
    -- 3. Satın almalar (13 parti) ve cihazlar (134 adet)
    --    Parti tarihi + garanti süresi, "garantisi 30/60 gün içinde biten" cihazları üretir.
    -- -----------------------------------------------------------------
    CREATE TEMP TABLE demo_batches (bno INTEGER, supplier TEXT, invoice TEXT, days_ago INTEGER, warranty_months INTEGER,
        note TEXT, n_lap INTEGER, n_desk INTEGER, n_mon INTEGER, n_prn INTEGER, n_net INTEGER, n_srv INTEGER, n_prj INTEGER)
        ON COMMIT DROP;
    INSERT INTO demo_batches VALUES
        ( 1, 'Mega Teknoloji A.Ş.',      'MT-2021-3301',  1680, 36, 'İlk büyük donanım yenilemesi',  6,6,4,2,0,1,1),
        ( 2, 'Anadolu Bilişim Ltd.',     'ANB-2022-0412', 1290, 36, 'Satış ve Üretim donanımı',      6,4,4,1,2,0,1),
        ( 3, 'NetSistem Ticaret',        'NS-2023-0118',  1080, 36, 'Ağ altyapısı genişletme',       1,0,0,0,2,1,0),
        ( 4, 'Anadolu Bilişim Ltd.',     'ANB-2023-0907',  905, 24, 'Yeni personel donanımı',        6,5,5,2,0,0,1),
        ( 5, 'Mega Teknoloji A.Ş.',      'MT-2024-1121',   710, 24, 'Muhasebe yenileme',             2,1,1,0,0,0,0),
        ( 6, 'Bilge Teknik Servis Ltd.', 'BTS-2024-0215',  680, 24, 'Yedek cihaz alımı',             2,1,1,1,0,0,0),
        ( 7, 'Anadolu Bilişim Ltd.',     'ANB-2024-0710',  520, 36, 'Ar-Ge ekibi donanımı',          8,3,5,1,1,0,1),
        ( 8, 'Ege Bilgisayar San. Tic.', 'EGE-2025-0044',  400, 36, 'Sunucu ve ofis yenileme',       5,2,4,1,1,1,0),
        ( 9, 'Mega Teknoloji A.Ş.',      'MT-2026-0130',   300, 24, 'Pazarlama ekibi',               4,1,3,1,1,0,0),
        (10, 'Anadolu Bilişim Ltd.',     'ANB-2026-0502',  200, 36, 'Yönetim ve Satış yenileme',     5,1,2,1,0,1,1),
        (11, 'Ege Bilgisayar San. Tic.', 'EGE-2026-0719',  120, 24, 'Lojistik saha cihazları',       4,1,1,0,1,0,0),
        (12, 'Marmara Ofis Sistemleri',  'MOS-2026-1003',   45, 36, 'Yeni işe alımlar için stok',    2,0,0,0,0,0,0),
        (13, 'Anadolu Bilişim Ltd.',     'ANB-2026-1028',   20, 36, 'Yedek dizüstü',                 1,0,0,0,0,0,0);

    -- Modeller: "marka|model|fiyat|..." (eski partiler eski modelleri alır)
    CREATE TEMP TABLE demo_models (cat TEXT, era TEXT, spec TEXT) ON COMMIT DROP;
    INSERT INTO demo_models VALUES
        ('LAP','OLD','Dell|Latitude 5400|21500|Intel Core i5-8365U|8|256|SSD|Windows|10 Pro'),
        ('LAP','OLD','HP|ProBook 450 G7|19800|Intel Core i5-10210U|8|256|SSD|Windows|10 Pro'),
        ('LAP','OLD','Lenovo|ThinkPad T490|23900|Intel Core i7-8565U|16|512|SSD|Windows|10 Pro'),
        ('LAP','OLD','Asus|ExpertBook P2451|17500|Intel Core i5-10210U|8|512|SSD|Windows|10 Pro'),
        ('LAP','NEW','Dell|Latitude 5440|42000|Intel Core i7-1355U|16|512|NVME|Windows|11 Pro'),
        ('LAP','NEW','Lenovo|ThinkPad T14 Gen 4|45500|Intel Core i7-1365U|16|512|NVME|Windows|11 Pro'),
        ('LAP','NEW','HP|EliteBook 840 G10|47900|Intel Core i5-1345U|16|512|NVME|Windows|11 Pro'),
        ('LAP','NEW','Asus|ExpertBook B5|38500|Intel Core i5-1335U|16|512|SSD|Windows|11 Pro'),
        ('LAP','NEW','Apple|MacBook Air M2|52000|Apple M2|16|512|SSD|macOS|14 Sonoma'),
        ('DSK','OLD','Dell|OptiPlex 3070|14500|Intel Core i5-9500|8|256|SSD|Windows|10 Pro'),
        ('DSK','OLD','HP|ProDesk 400 G6|13900|Intel Core i5-9500|8|1000|HDD|Windows|10 Pro'),
        ('DSK','NEW','Dell|OptiPlex 7010|29500|Intel Core i7-13700|16|512|NVME|Windows|11 Pro'),
        ('DSK','NEW','Lenovo|ThinkCentre M70q Gen 4|24800|Intel Core i5-13400T|16|512|NVME|Windows|11 Pro'),
        ('DSK','NEW','HP|ProDesk 400 G9|23500|Intel Core i5-12500|16|512|SSD|Windows|11 Pro'),
        ('SRV','OLD','HPE|ProLiant DL380 Gen10|165000|Intel Xeon Silver 4210|64|4000|SSD|Windows Server|2019'),
        ('SRV','NEW','Dell|PowerEdge R650|310000|Intel Xeon Gold 5318Y|128|8000|NVME|Ubuntu Server|22.04'),
        ('SRV','NEW','Lenovo|ThinkSystem SR630 V2|285000|Intel Xeon Silver 4314|128|4000|SSD|VMware ESXi|8.0'),
        ('MON','OLD','Dell|P2419H|2900|23.8|1920x1080|IPS'),
        ('MON','OLD','Philips|243V7QDSB|2100|23.8|1920x1080|IPS'),
        ('MON','OLD','Samsung|S24F350|1900|24|1920x1080|VA'),
        ('MON','NEW','Dell|P2422H|6900|23.8|1920x1080|IPS'),
        ('MON','NEW','LG|27UL500-W|8900|27|3840x2160|IPS'),
        ('MON','NEW','Samsung|S27R650|7400|27|1920x1080|IPS'),
        ('MON','NEW','Philips|272E1GAJ|6200|27|1920x1080|VA'),
        ('PRN','OLD','HP|LaserJet Pro M404dn|9500|LASER|false|true'),
        ('PRN','OLD','Brother|HL-L5100DN|8700|LASER|false|true'),
        ('PRN','NEW','Canon|i-SENSYS MF453dw|14500|MULTIFUNCTION|false|true'),
        ('PRN','NEW','Epson|EcoTank L6270|11200|INKJET|true|true'),
        ('PRN','NEW','HP|Color LaserJet Pro M454dw|18900|LASER|true|true'),
        ('NET','OLD','Cisco|Catalyst 2960X-24TS|38000|SWITCH|24'),
        ('NET','OLD','MikroTik|CCR2004-16G-2S+|21000|ROUTER|16'),
        ('NET','NEW','Cisco|Catalyst 9200L-24P|68000|SWITCH|24'),
        ('NET','NEW','Ubiquiti|UniFi U6 Pro|7800|ACCESS_POINT|1'),
        ('NET','NEW','Fortinet|FortiGate 60F|42000|FIREWALL|10'),
        ('NET','NEW','Aruba|Instant On AP22|6100|ACCESS_POINT|1'),
        ('PRJ','OLD','Epson|EB-X41|9800'),
        ('PRJ','NEW','BenQ|MW560|14900'),
        ('PRJ','NEW','Optoma|W400LVe|13800');

    -- Cihaz kartları + hedef son durum (target)
    CREATE TEMP TABLE demo_assets (asset_id INTEGER PRIMARY KEY, cat TEXT, bno INTEGER, k INTEGER, shared BOOLEAN,
        target TEXT, purchase_ts TIMESTAMPTZ, final_emp INTEGER, end_ts TIMESTAMPTZ) ON COMMIT DROP;

    INSERT INTO purchases (supplier_id, invoice_number, purchase_date, notes, created_by_id, created_at)
    SELECT s.supplier_id, b.invoice, current_date - b.days_ago, b.note, v_admin_emp,
           (current_date - b.days_ago)::TIMESTAMPTZ + INTERVAL '11 hours'
      FROM demo_batches b JOIN suppliers s ON s.name = b.supplier;

    n := 0;
    FOR r IN SELECT b.*, p.purchase_id, p.purchase_date FROM demo_batches b
             JOIN purchases p ON p.invoice_number = b.invoice ORDER BY b.bno LOOP
        FOR a IN SELECT c.cat, g.k
                   FROM (VALUES ('LAP', r.n_lap), ('DSK', r.n_desk), ('MON', r.n_mon), ('PRN', r.n_prn),
                                ('NET', r.n_net), ('SRV', r.n_srv), ('PRJ', r.n_prj)) c(cat, cnt)
                   CROSS JOIN LATERAL generate_series(1, c.cnt) g(k) LOOP
            n := n + 1;
            -- Model: parti 4 ve öncesi eski, sonrası yeni modeller
            SELECT (array_agg(m.spec ORDER BY m.spec))[1 + (a.k + r.bno) % count(*)] INTO v_txt
              FROM demo_models m
             WHERE m.cat = a.cat AND m.era = CASE WHEN r.bno <= 4 THEN 'OLD' ELSE 'NEW' END;

            INSERT INTO assets (asset_tag, category_id, spec_type, department_id, purchase_id, brand, model,
                                serial_number, purchase_price, warranty_start_date, warranty_end_date,
                                physical_condition, created_at, updated_at)
            SELECT CASE a.cat WHEN 'LAP' THEN 'LT' WHEN 'DSK' THEN 'PC' WHEN 'MON' THEN 'MN' WHEN 'PRN' THEN 'YZ'
                              WHEN 'NET' THEN 'AG' WHEN 'SRV' THEN 'SV' ELSE 'PJ' END
                       || '-' || lpad(n::TEXT, 4, '0'),
                   c.category_id, c.spec_type,
                   CASE a.cat
                       WHEN 'PRN' THEN (SELECT department_id FROM departments WHERE name =
                           (ARRAY['Muhasebe','Satış','Üretim','İnsan Kaynakları','Lojistik','Ar-Ge',
                                  'Pazarlama','Müşteri Hizmetleri','Yönetim','Satış'])[1 + n % 10])
                       WHEN 'PRJ' THEN (SELECT department_id FROM departments WHERE name =
                           (ARRAY['Yönetim','Satış','Ar-Ge','İnsan Kaynakları','Pazarlama'])[1 + n % 5])
                       WHEN 'NET' THEN (SELECT department_id FROM departments WHERE name = 'Bilgi Teknolojileri')
                       WHEN 'SRV' THEN (SELECT department_id FROM departments WHERE name = 'Bilgi Teknolojileri')
                   END,
                   r.purchase_id, pg_temp.part(v_txt, 1), pg_temp.part(v_txt, 2),
                   upper(left(pg_temp.ascii_lower(pg_temp.part(v_txt, 1)), 3)) || '-' || to_char(r.purchase_date, 'YY')
                       || lpad((n * 7919 % 100000)::TEXT, 5, '0'),
                   pg_temp.part(v_txt, 3)::NUMERIC,
                   r.purchase_date, (r.purchase_date + make_interval(months => r.warranty_months))::DATE,
                   CASE WHEN r.bno >= 12 THEN 'NEW' ELSE 'GOOD' END,
                   r.purchase_date::TIMESTAMPTZ + INTERVAL '14 hours', r.purchase_date::TIMESTAMPTZ + INTERVAL '14 hours'
              FROM asset_categories c
             WHERE c.name = CASE a.cat WHEN 'LAP' THEN 'Dizüstü Bilgisayar' WHEN 'DSK' THEN 'Masaüstü Bilgisayar'
                                       WHEN 'MON' THEN 'Monitör' WHEN 'PRN' THEN 'Yazıcı' WHEN 'NET' THEN 'Ağ Cihazı'
                                       WHEN 'SRV' THEN 'Sunucu' ELSE 'Projeksiyon Cihazı' END
            RETURNING asset_id INTO v_id;

            -- Teknik özellik satırı
            IF a.cat IN ('LAP', 'DSK', 'SRV') THEN
                INSERT INTO computer_specs (asset_id, computer_kind, cpu, ram_gb, storage_gb, storage_type, os_name, os_version)
                VALUES (v_id, CASE a.cat WHEN 'LAP' THEN 'LAPTOP' WHEN 'DSK' THEN 'DESKTOP' ELSE 'SERVER' END,
                        pg_temp.part(v_txt, 4), pg_temp.part(v_txt, 5)::INTEGER, pg_temp.part(v_txt, 6)::INTEGER,
                        pg_temp.part(v_txt, 7), pg_temp.part(v_txt, 8), pg_temp.part(v_txt, 9));
            ELSIF a.cat = 'MON' THEN
                INSERT INTO monitor_specs (asset_id, screen_size_inch, resolution, panel_type)
                VALUES (v_id, pg_temp.part(v_txt, 4)::NUMERIC, pg_temp.part(v_txt, 5), pg_temp.part(v_txt, 6));
            ELSIF a.cat = 'PRN' THEN
                INSERT INTO printer_specs (asset_id, printer_type, is_color, is_duplex, ip_address)
                VALUES (v_id, pg_temp.part(v_txt, 4), pg_temp.part(v_txt, 5)::BOOLEAN, pg_temp.part(v_txt, 6)::BOOLEAN,
                        ('10.20.' || (n % 10) || '.' || (50 + n % 150))::INET);
            ELSIF a.cat = 'NET' THEN
                INSERT INTO network_device_specs (asset_id, device_type, port_count, ip_address, mac_address, firmware_version)
                VALUES (v_id, pg_temp.part(v_txt, 4), pg_temp.part(v_txt, 5)::INTEGER,
                        ('10.10.0.' || (n % 250 + 1))::INET,
                        ('00:1a:2b:' || lpad(to_hex(n % 256), 2, '0') || ':' || lpad(to_hex(n * 7 % 256), 2, '0') || ':01')::MACADDR,
                        CASE WHEN r.bno <= 4 THEN '7.0.12' ELSE '7.4.3' END);
            END IF;

            -- Hedef son durum (açıklanabilir kural tablosu)
            INSERT INTO demo_assets (asset_id, cat, bno, k, shared, target, purchase_ts)
            VALUES (v_id, a.cat, r.bno, a.k, a.cat IN ('PRN', 'NET', 'SRV', 'PRJ'),
                CASE
                    WHEN r.bno = 1 AND a.cat IN ('LAP', 'DSK') AND a.k <= 3       THEN 'RETIRED'
                    WHEN r.bno = 1 AND a.cat IN ('MON', 'PRN', 'SRV', 'PRJ') AND a.k = 1 THEN 'RETIRED'
                    WHEN r.bno = 2 AND a.cat = 'DSK' AND a.k = 1                   THEN 'RETIRED'
                    WHEN r.bno = 1 AND a.cat = 'LAP' AND a.k = 4                   THEN 'FAULTY'
                    WHEN r.bno = 2 AND a.cat IN ('LAP', 'PRN', 'NET') AND a.k = 1  THEN 'FAULTY'
                    WHEN r.bno = 4 AND a.cat IN ('LAP', 'DSK', 'MON') AND a.k = 1  THEN 'FAULTY'
                    WHEN r.bno = 7 AND a.cat = 'LAP' AND a.k = 1                   THEN 'FAULTY'
                    WHEN r.bno = 4 AND a.cat = 'LAP' AND a.k = 2                   THEN 'MAINT_ASSIGNED'
                    WHEN r.bno = 10 AND a.cat = 'LAP' AND a.k = 1                  THEN 'MAINT_ASSIGNED'
                    WHEN r.bno = 7 AND a.cat = 'LAP' AND a.k IN (2, 3)             THEN 'MAINT_FREE'
                    WHEN r.bno = 8 AND a.cat = 'SRV'                               THEN 'MAINT_FREE'
                    WHEN r.bno = 4 AND a.cat = 'PRN' AND a.k = 1                   THEN 'MAINT_FREE'
                    WHEN a.cat IN ('PRN', 'NET', 'SRV', 'PRJ')                     THEN 'AVAILABLE'
                    WHEN r.bno >= 12                                               THEN 'AVAILABLE'
                    WHEN a.cat = 'MON' AND a.k % 2 = 0                             THEN 'AVAILABLE'
                    ELSE 'ASSIGNED'
                END,
                r.purchase_date::TIMESTAMPTZ + INTERVAL '14 hours');

            -- İlk konum: teslim alındığı gün BT deposu
            INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
            VALUES (v_id, 'Merkez Bina', 'Bodrum', 'BT Deposu', r.purchase_date::TIMESTAMPTZ + INTERVAL '15 hours',
                    v_admin_emp, 'Satın alma sonrası depoya giriş');
        END LOOP;
    END LOOP;

    -- Emekli/arızalı cihazların olay geçmişi bu ana kadar biter
    UPDATE demo_assets SET end_ts = CASE target
        WHEN 'RETIRED' THEN v_now - make_interval(days => 40 + (asset_id * 37) % 260)
        WHEN 'FAULTY'  THEN v_now - make_interval(days => 3 + (asset_id * 13) % 25)
        ELSE v_now - INTERVAL '2 days' END;

    -- Son zimmet sahipleri: önce yeni bilgisayarlar, kişi başına en fazla 1 bilgisayar
    i := 0;
    FOR a IN SELECT * FROM demo_assets WHERE target IN ('ASSIGNED', 'MAINT_ASSIGNED') AND cat IN ('LAP', 'DSK')
             ORDER BY (target = 'MAINT_ASSIGNED') DESC, purchase_ts DESC, asset_id LOOP
        i := i + 1;
        IF i <= array_length(v_final_pool, 1) THEN
            UPDATE demo_assets SET final_emp = v_final_pool[i] WHERE asset_id = a.asset_id;
        ELSE
            UPDATE demo_assets SET target = 'AVAILABLE' WHERE asset_id = a.asset_id;   -- yedek (boşta) cihaz
        END IF;
    END LOOP;
    UPDATE demo_assets SET final_emp = v_final_pool[1 + (asset_id * 11) % array_length(v_final_pool, 1)]
     WHERE target = 'ASSIGNED' AND cat = 'MON';

    -- -----------------------------------------------------------------
    -- 4. Zimmet / iade / devir geçmişi (kişisel cihazlar, her cihaz kendi zaman çizgisinde)
    -- -----------------------------------------------------------------
    FOR a IN SELECT * FROM demo_assets WHERE NOT shared ORDER BY asset_id LOOP
        v_t := GREATEST(a.purchase_ts + make_interval(days => pg_temp.rnd(3, 15)), v_now - INTERVAL '900 days');
        n := CASE WHEN a.bno <= 4 THEN pg_temp.rnd(1, 3) WHEN a.bno <= 9 THEN pg_temp.rnd(0, 2) ELSE 0 END;
        IF a.target IN ('RETIRED', 'FAULTY') AND n = 0 THEN n := 1; END IF;
        v_emp := NULL;
        FOR k IN 1..n LOOP
            v_t2 := v_t + make_interval(days => pg_temp.rnd(60, 280));         -- iade anı
            EXIT WHEN v_t2 > a.end_ts - INTERVAL '10 days';
            IF v_emp IS NULL THEN                                             -- yeni zimmet (devirde zaten açıldı)
                SELECT x INTO v_emp FROM unnest(v_emps) x JOIN employees e ON e.employee_id = x
                 WHERE e.hire_date < v_t::DATE ORDER BY random() LIMIT 1;
                EXIT WHEN v_emp IS NULL;
                v_t := pg_temp.work_ts(v_t);
                INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at)
                VALUES (a.asset_id, v_emp, v_it[pg_temp.rnd(1, array_length(v_it, 1))], v_t,
                        CASE WHEN k = 1 AND a.bno >= 5 THEN 'NEW' ELSE 'GOOD' END,
                        v_t + make_interval(hours => pg_temp.rnd(1, 20)));
            END IF;
            v_t2 := pg_temp.work_ts(v_t2);
            v_cond := pg_temp.pick(ARRAY['GOOD','GOOD','GOOD','FAIR','FAIR','POOR','DAMAGED']);
            IF k < n AND random() < 0.35 THEN
                -- DEVİR: aynı anda iade (TRANSFER) + yeni zimmet; fn_transfer_asset ile aynı iki adım
                UPDATE assignments SET returned_at = v_t2, returned_by_id = v_it[pg_temp.rnd(1, array_length(v_it, 1))],
                       return_type = 'TRANSFER', return_condition = CASE WHEN v_cond = 'DAMAGED' THEN 'FAIR' ELSE v_cond END
                 WHERE asset_id = a.asset_id AND returned_at IS NULL;
                SELECT x INTO v_emp FROM unnest(v_emps) x JOIN employees e ON e.employee_id = x
                 WHERE e.hire_date < v_t2::DATE AND x <> v_emp ORDER BY random() LIMIT 1;
                INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at, notes)
                VALUES (a.asset_id, v_emp, v_it[pg_temp.rnd(1, array_length(v_it, 1))], v_t2,
                        CASE WHEN v_cond = 'DAMAGED' THEN 'FAIR' ELSE v_cond END,
                        v_t2 + make_interval(hours => pg_temp.rnd(1, 30)), 'Departman içi devir');
                v_t := v_t2;
            ELSE
                -- İADE: fn_return_asset'teki UPDATE'in aynısı, returned_at geçmiş tarihli
                UPDATE assignments SET returned_at = v_t2, returned_by_id = v_it[pg_temp.rnd(1, array_length(v_it, 1))],
                       return_type = 'RETURN', return_condition = v_cond,
                       damage_description = CASE WHEN v_cond = 'DAMAGED' THEN pg_temp.pick(ARRAY[
                           'Kasada çatlak ve menteşe gevşekliği', 'Ekranda çizik ve ölü pikseller',
                           'Klavyede sıvı teması izi', 'Şarj soketi hasarlı', 'Kasa köşesi ezik'])
                           ELSE NULL END
                 WHERE asset_id = a.asset_id AND returned_at IS NULL;
                v_emp := NULL;
                v_t := v_t2 + make_interval(days => pg_temp.rnd(4, 45));
            END IF;
        END LOOP;
        -- Devirle açılmış ama döngü bittiği için açık kalan zimmet: hedef ASSIGNED değilse iade et
        IF v_emp IS NOT NULL AND a.final_emp IS NULL THEN
            UPDATE assignments SET returned_at = LEAST(v_t + make_interval(days => pg_temp.rnd(30, 120)), a.end_ts - INTERVAL '5 days'),
                   returned_by_id = v_it[1], return_type = 'RETURN', return_condition = 'FAIR'
             WHERE asset_id = a.asset_id AND returned_at IS NULL;
            v_t := LEAST(v_t + make_interval(days => pg_temp.rnd(30, 120)), a.end_ts - INTERVAL '5 days') + INTERVAL '3 days';
            v_emp := NULL;
        END IF;

        -- Son (aktif) zimmet
        IF a.final_emp IS NOT NULL AND v_emp IS NOT DISTINCT FROM a.final_emp THEN
            NULL;                           -- devirle zaten son sahibine geçmiş: zimmet açık kalır
        ELSIF a.final_emp IS NOT NULL THEN
            IF v_emp IS NOT NULL THEN       -- son sahibine devir (iade TRANSFER + yeni zimmet)
                UPDATE assignments SET returned_at = pg_temp.work_ts(GREATEST(v_t + INTERVAL '30 days', v_now - INTERVAL '200 days',
                           (SELECT hire_date FROM employees WHERE employee_id = a.final_emp) + INTERVAL '1 day')),
                       returned_by_id = v_it[1], return_type = 'TRANSFER', return_condition = 'GOOD'
                 WHERE asset_id = a.asset_id AND returned_at IS NULL
                 RETURNING returned_at INTO v_t;
            ELSE
                SELECT GREATEST(v_t, e.hire_date::TIMESTAMPTZ, v_now - make_interval(days => pg_temp.rnd(15, 330)))
                  INTO v_t FROM employees e WHERE e.employee_id = a.final_emp;
                v_t := pg_temp.work_ts(LEAST(v_t, v_now - INTERVAL '2 days'));
            END IF;
            INSERT INTO assignments (asset_id, employee_id, assigned_by_id, assigned_at, delivery_condition, acknowledged_at)
            VALUES (a.asset_id, a.final_emp, v_it[pg_temp.rnd(1, array_length(v_it, 1))], v_t,
                    CASE WHEN a.bno >= 9 AND v_emp IS NULL THEN 'NEW' ELSE 'GOOD' END,
                    -- son günlerde verilen bazı cihazların teslim onayı henüz yok
                    CASE WHEN v_t > v_now - INTERVAL '10 days' AND random() < 0.6 THEN NULL
                         ELSE LEAST(v_t + make_interval(hours => pg_temp.rnd(1, 30)), v_now - INTERVAL '1 hour') END);
            -- Cihaz kullanıcının ofisine taşındı
            INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
            SELECT a.asset_id, p.building, p.floor, p.room, v_t + INTERVAL '1 hour', v_admin_emp, 'Zimmet sonrası kullanıcı ofisi'
              FROM employees e JOIN departments d ON d.department_id = e.department_id
              JOIN demo_dept_plan p ON p.dept = d.name
             WHERE e.employee_id = a.final_emp;
        END IF;
    END LOOP;

    -- Ortak cihazların kurulum yeri (departman ofisi / sistem odası)
    INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
    SELECT da.asset_id,
           CASE WHEN da.cat IN ('NET', 'SRV') THEN 'Merkez Bina' ELSE p.building END,
           CASE WHEN da.cat IN ('NET', 'SRV') THEN 'Bodrum' ELSE p.floor END,
           CASE WHEN da.cat IN ('NET', 'SRV') THEN 'Sistem Odası'
                WHEN da.cat = 'PRJ' THEN 'Toplantı Salonu' ELSE p.room END,
           da.purchase_ts + make_interval(days => 3 + da.asset_id % 6), v_admin_emp, 'Kurulum'
      FROM demo_assets da JOIN assets s ON s.asset_id = da.asset_id
      JOIN departments d ON d.department_id = s.department_id
      LEFT JOIN demo_dept_plan p ON p.dept = d.name
     WHERE da.shared;

    -- -----------------------------------------------------------------
    -- 5. Destek talepleri (son 12 ay, mevsimsel yoğunluk) + yorumlar
    --    Cihaza bağlı talep: o anda o cihaz kimdeyse talebi o açar (çalışan yalnızca kendi cihazını bağlar).
    -- -----------------------------------------------------------------
    CREATE TEMP TABLE demo_ticket_templates (cat TEXT, ttype TEXT, with_asset BOOLEAN, title TEXT, descr TEXT, solution TEXT)
        ON COMMIT DROP;
    INSERT INTO demo_ticket_templates VALUES
        ('HARDWARE','INCIDENT',true,'Bilgisayar açılmıyor','Güç düğmesine basınca ışık yanıyor ama ekran gelmiyor.','RAM modülü yeniden takıldı, cihaz açılıyor.'),
        ('HARDWARE','INCIDENT',true,'Ekran titriyor','Ekran özellikle sabahları titriyor ve kararıyor.','Ekran kablosu değiştirildi, sorun giderildi.'),
        ('HARDWARE','INCIDENT',true,'Klavyede bazı tuşlar çalışmıyor','Ğ, Ü ve Enter tuşları basmıyor.','Klavye değiştirildi.'),
        ('HARDWARE','INCIDENT',true,'Batarya çok çabuk bitiyor','Tam şarjla 40 dakika dayanıyor.','Batarya garanti kapsamında yenilendi.'),
        ('HARDWARE','INCIDENT',true,'Bilgisayar aşırı ısınıyor ve kapanıyor','Toplantı sırasında iki kez kendiliğinden kapandı.','Fan temizlendi, termal macun yenilendi.'),
        ('HARDWARE','INCIDENT',true,'Fan sesi çok yüksek','Fan sürekli yüksek devirde çalışıyor.','BIOS güncellendi, fan profili düzeltildi.'),
        ('HARDWARE','INCIDENT',true,'Monitör görüntü vermiyor','Monitörün güç ışığı yanıyor, görüntü yok.','HDMI kablosu arızalıydı, değiştirildi.'),
        ('HARDWARE','INCIDENT',true,'USB portları çalışmıyor','Fare ve flash bellek tanınmıyor.','USB sürücüleri yeniden yüklendi.'),
        ('SOFTWARE','INCIDENT',true,'Windows güncellemesi sonrası yavaşlama','Son güncellemeden beri açılış 5 dakika sürüyor.','Başlangıç programları düzenlendi, disk denetimi yapıldı.'),
        ('SOFTWARE','INCIDENT',true,'Antivirüs tehdit uyarısı veriyor','İndirilen bir ekte tehdit bulundu uyarısı çıktı.','Tam tarama yapıldı, dosya karantinaya alındı.'),
        ('SOFTWARE','INCIDENT',false,'Outlook açılırken donuyor','Outlook profil yüklenirken takılıyor.','Outlook profili yeniden oluşturuldu.'),
        ('SOFTWARE','INCIDENT',false,'ERP programına giriş yapılamıyor','Kullanıcı adı doğru olduğu halde giriş reddediliyor.','ERP hesabının kilidi açıldı, parola sıfırlandı.'),
        ('SOFTWARE','INCIDENT',false,'Excel makroları çalışmıyor','Rapor şablonundaki makrolar engellendi uyarısı veriyor.','Güvenilir konum tanımlandı.'),
        ('SOFTWARE','REQUEST',false,'Adobe Acrobat kurulumu talebi','Sözleşmeleri düzenlemek için Acrobat Pro gerekiyor.','Lisans atandı ve kurulum yapıldı.'),
        ('SOFTWARE','REQUEST',false,'AutoCAD kurulumu talebi','Yeni proje için AutoCAD LT gerekiyor.','Kurulum tamamlandı, lisans etkinleştirildi.'),
        ('SOFTWARE','REQUEST',false,'Office lisans uyarısı','Office ürün etkinleştirme uyarısı veriyor.','Lisans yeniden etkinleştirildi.'),
        ('NETWORK','INCIDENT',false,'Wi-Fi bağlantısı sık kopuyor','Kat 2 toplantı odası civarında bağlantı düşüyor.','Erişim noktası kanalı değiştirildi.'),
        ('NETWORK','INCIDENT',false,'İnternet çok yavaş','Sayfalar çok geç açılıyor.','Switch portundaki hata giderildi.'),
        ('NETWORK','INCIDENT',false,'Ortak klasöre erişilemiyor','\\dosya-sunucusu\muhasebe klasörü açılmıyor.','Klasör izinleri düzeltildi.'),
        ('NETWORK','INCIDENT',false,'VPN bağlantı sorunu','Evden çalışırken VPN bağlanmıyor.','VPN istemcisi güncellendi, sertifika yenilendi.'),
        ('OTHER','REQUEST',false,'Yeni personel için hesap ve cihaz talebi','Ekibe katılacak çalışan için hesap ve dizüstü gerekiyor.','Hesap açıldı, cihaz hazırlandı.'),
        ('OTHER','REQUEST',false,'E-posta grubuna ekleme talebi','Proje e-posta grubuna eklenmek istiyorum.','Kullanıcı gruba eklendi.'),
        ('OTHER','REQUEST',false,'Toplantı odası projeksiyon desteği','Yarınki sunum için projeksiyon kurulumu gerekiyor.','Kurulum yapıldı, test edildi.'),
        ('OTHER','INCIDENT',false,'Yazıcıdan çıktı alınamıyor','Kat yazıcısı belgeleri kuyrukta bekletiyor.','Yazdırma kuyruğu temizlendi, sürücü güncellendi.');

    -- Ay ağırlıkları (0 = bu ay, 11 = 11 ay önce): Eylül-Ekim ve Ocak yoğun
    FOR r IN SELECT m, w FROM unnest(ARRAY[20,13,17,14,10,8,9,11,12,15,10,12]) WITH ORDINALITY AS t(w, m) LOOP
        FOR k IN 1..r.w LOOP
            -- talep anı: ilgili ay içinde rastgele bir gün
            v_t := pg_temp.work_ts(v_now - make_interval(days => (r.m - 1)::INTEGER * 30 + pg_temp.rnd(0, 29)));
            SELECT * INTO a FROM demo_ticket_templates ORDER BY random() LIMIT 1;
            v_id := NULL; v_emp := NULL;
            IF a.with_asset OR random() < 0.3 THEN          -- o anda zimmetli bir demo cihazı bul
                SELECT s.asset_id, s.employee_id INTO v_id, v_emp
                  FROM assignments s JOIN demo_assets da ON da.asset_id = s.asset_id
                 WHERE s.assigned_at < v_t AND (s.returned_at IS NULL OR s.returned_at > v_t)
                   AND (a.cat <> 'HARDWARE' OR da.cat IN ('LAP', 'DSK', 'MON'))
                 ORDER BY random() LIMIT 1;
            END IF;
            IF v_emp IS NULL THEN
                SELECT x INTO v_emp FROM unnest(v_emps) x JOIN employees e ON e.employee_id = x
                 WHERE e.hire_date < v_t::DATE ORDER BY random() LIMIT 1;
                v_id := NULL;
            END IF;
            v_prio := pg_temp.pick(ARRAY['LOW','LOW','LOW','MEDIUM','MEDIUM','MEDIUM','MEDIUM','HIGH','HIGH','CRITICAL']);
            IF a.cat = 'OTHER' AND v_prio = 'CRITICAL' THEN v_prio := 'MEDIUM'; END IF;

            INSERT INTO support_tickets (requester_id, asset_id, ticket_type, category, title, description, priority,
                                         created_at, updated_at, updated_by_id)
            VALUES (v_emp, v_id, a.ttype, a.cat, a.title, a.descr, v_prio, v_t, v_t, v_emp)
            RETURNING ticket_id INTO n;

            -- Durum akışı: süreler önceliğe göre; şimdiye ulaşan adımda veya v_stop aşamasında akış durur.
            -- Yeni talepler büyük olasılıkla henüz açıktır; az sayıda eski talep de uzun süredir bekler.
            v_stop := CASE
                WHEN v_t > v_now - INTERVAL '2 days'  THEN (ARRAY[1, 1, 2])[pg_temp.rnd(1, 3)]
                WHEN v_t > v_now - INTERVAL '8 days'  THEN (ARRAY[1, 2, 2, 3, 4])[pg_temp.rnd(1, 5)]
                WHEN v_t > v_now - INTERVAL '21 days' THEN (ARRAY[2, 3, 4, 4, 5, 5])[pg_temp.rnd(1, 6)]
                WHEN random() < 0.04                  THEN (ARRAY[2, 3])[pg_temp.rnd(1, 2)]
                ELSE 5 END;
            v_itp := v_it[pg_temp.rnd(1, array_length(v_it, 1))];
            IF v_stop = 5 AND random() < 0.05 AND v_t < v_now - INTERVAL '3 days' THEN
                v_t := v_t + make_interval(hours => pg_temp.rnd(1, 6));
                UPDATE support_tickets SET status = 'CLOSED', updated_at = v_t, updated_by_id = v_itp,
                       resolution_note = 'Mükerrer talep; aynı konudaki önceki talep üzerinden çözüldü.'
                 WHERE ticket_id = n;
                CONTINUE;
            END IF;
            v_t := v_t + CASE v_prio WHEN 'CRITICAL' THEN make_interval(mins => pg_temp.rnd(15, 90))
                                     WHEN 'HIGH'     THEN make_interval(hours => pg_temp.rnd(1, 5))
                                     WHEN 'MEDIUM'   THEN make_interval(hours => pg_temp.rnd(2, 20))
                                     ELSE make_interval(hours => pg_temp.rnd(6, 60)) END;
            CONTINUE WHEN v_t > v_now OR v_stop = 1;
            UPDATE support_tickets SET status = 'IN_PROGRESS', assigned_to_id = v_itp, updated_at = v_t, updated_by_id = v_itp
             WHERE ticket_id = n;
            INSERT INTO ticket_comments (ticket_id, author_id, body, created_at)
            VALUES (n, v_itp, pg_temp.pick(ARRAY['Talebinizi aldım, inceliyorum.', 'Uzaktan bağlanıp kontrol edeceğim.',
                    'Müsait olduğunuzda masanıza geleceğim.', 'Cihazı BT ofisine getirebilir misiniz?']),
                    LEAST(v_t + INTERVAL '5 minutes', v_now));

            CONTINUE WHEN v_stop = 2;
            IF v_stop = 3 OR random() < 0.25 THEN             -- parça / kullanıcı bekleniyor
                v_t := v_t + make_interval(hours => pg_temp.rnd(2, 30));
                CONTINUE WHEN v_t > v_now;
                UPDATE support_tickets SET status = 'WAITING', updated_at = v_t, updated_by_id = v_itp WHERE ticket_id = n;
                INSERT INTO ticket_comments (ticket_id, author_id, body, created_at)
                VALUES (n, v_itp, pg_temp.pick(ARRAY['Yedek parça siparişi verildi, bekleniyor.',
                        'Tedarikçiden dönüş bekleniyor.', 'Sizden ekran görüntüsü bekliyorum.']), LEAST(v_t + INTERVAL '2 minutes', v_now));
                CONTINUE WHEN v_stop = 3;
                v_t := v_t + make_interval(days => pg_temp.rnd(1, 6));
                CONTINUE WHEN v_t > v_now;
                UPDATE support_tickets SET status = 'IN_PROGRESS', updated_at = v_t, updated_by_id = v_itp WHERE ticket_id = n;
            END IF;

            v_t := v_t + CASE v_prio WHEN 'CRITICAL' THEN make_interval(hours => pg_temp.rnd(1, 6))
                                     WHEN 'HIGH'     THEN make_interval(hours => pg_temp.rnd(3, 24))
                                     WHEN 'MEDIUM'   THEN make_interval(hours => pg_temp.rnd(6, 72))
                                     ELSE make_interval(hours => pg_temp.rnd(24, 140)) END;
            CONTINUE WHEN v_t > v_now;
            UPDATE support_tickets SET status = 'RESOLVED', resolution_note = a.solution, updated_at = v_t, updated_by_id = v_itp
             WHERE ticket_id = n;
            IF random() < 0.4 THEN
                INSERT INTO ticket_comments (ticket_id, author_id, body, created_at)
                VALUES (n, v_emp, pg_temp.pick(ARRAY['Teşekkürler, şimdi çalışıyor.', 'Sorun çözüldü, elinize sağlık.',
                        'Hızlı dönüş için teşekkürler.']), LEAST(v_t + make_interval(mins => pg_temp.rnd(10, 300)), v_now));
            END IF;

            v_t := v_t + make_interval(hours => pg_temp.rnd(20, 96));
            CONTINUE WHEN v_t > v_now OR v_stop = 4;
            UPDATE support_tickets SET status = 'CLOSED', updated_at = v_t, updated_by_id = v_itp,
                   resolution_note = a.solution || ' Kullanıcı çözümü onayladı, talep kapatıldı.'
             WHERE ticket_id = n;
        END LOOP;
    END LOOP;

    -- -----------------------------------------------------------------
    -- 6. Arıza kayıtları
    --    (a) donanım talebinden doğan arızalar (talebe bağlı, aynı cihaz)
    --    (b) tekrarlayan arızalı 6 cihaz (son 180 günde 3-4 arıza)
    --    (c) son durumu FAULTY olan cihazların açık/çözülemeyen arızası
    -- -----------------------------------------------------------------
    FOR r IN SELECT t.* FROM support_tickets t JOIN demo_assets da ON da.asset_id = t.asset_id
             WHERE t.category = 'HARDWARE' AND t.ticket_type = 'INCIDENT' ORDER BY t.ticket_id LOOP
        CONTINUE WHEN random() < 0.35;
        v_t := r.created_at + make_interval(hours => pg_temp.rnd(1, 8));
        CONTINUE WHEN v_t > v_now;
        INSERT INTO fault_records (asset_id, ticket_id, reported_by_id, fault_type, severity, description, cause, action_taken,
                                   status, reported_at, resolved_at, resolution_note, updated_at)
        VALUES (r.asset_id, r.ticket_id, coalesce(r.assigned_to_id, v_it[1]), 'HARDWARE',
                CASE r.priority WHEN 'LOW' THEN 'LOW' WHEN 'CRITICAL' THEN 'HIGH' ELSE r.priority END,
                r.title || ': ' || r.description,
                CASE WHEN r.resolved_at IS NOT NULL THEN pg_temp.pick(ARRAY['Parça ömrünü tamamlamış',
                     'Toz birikmesi', 'Kullanıcı kaynaklı fiziksel darbe', 'Üretim hatası']) END,
                CASE WHEN r.resolved_at IS NOT NULL THEN r.resolution_note END,
                CASE WHEN r.resolved_at IS NOT NULL THEN 'RESOLVED'
                     WHEN r.status = 'OPEN' THEN 'OPEN' ELSE 'INVESTIGATING' END,
                v_t, CASE WHEN r.resolved_at IS NOT NULL THEN GREATEST(r.resolved_at, v_t) END,
                CASE WHEN r.resolved_at IS NOT NULL THEN 'Onarıldı, cihaz kullanıma döndü.' END,
                coalesce(GREATEST(r.resolved_at, v_t), v_t));
    END LOOP;

    -- (b) Tekrarlayan arızalar: hedefi ASSIGNED olan 4 bilgisayar + 1 yazıcı + 1 ağ cihazı
    FOR a IN SELECT * FROM (
                 (SELECT * FROM demo_assets WHERE target = 'ASSIGNED' AND cat = 'LAP' ORDER BY bno, asset_id LIMIT 3)
                 UNION ALL (SELECT * FROM demo_assets WHERE target = 'ASSIGNED' AND cat = 'DSK' ORDER BY bno, asset_id LIMIT 1)
                 UNION ALL (SELECT * FROM demo_assets WHERE target = 'AVAILABLE' AND cat = 'PRN' ORDER BY asset_id LIMIT 1)
                 UNION ALL (SELECT * FROM demo_assets WHERE target = 'AVAILABLE' AND cat = 'NET' ORDER BY asset_id LIMIT 1)) q LOOP
        n := pg_temp.rnd(3, 4);
        FOR k IN 1..n LOOP
            v_t := pg_temp.work_ts(v_now - make_interval(days => 170 - (k - 1) * (160 / n) - pg_temp.rnd(0, 10)));
            v_txt := CASE a.cat WHEN 'PRN' THEN pg_temp.pick(ARRAY['Kağıt sıkışması','Toner tanınmıyor','Baskıda çizgiler'])
                                WHEN 'NET' THEN pg_temp.pick(ARRAY['Port bağlantısı düşüyor','Cihaz kendiliğinden yeniden başlıyor'])
                                ELSE pg_temp.pick(ARRAY['Mavi ekran hatası (BSOD)','Disk hata veriyor','Ekran kararıyor','Aşırı ısınma']) END;
            INSERT INTO fault_records (asset_id, reported_by_id, fault_type, severity, description, cause, action_taken,
                                       status, reported_at, resolved_at, resolution_note, updated_at)
            VALUES (a.asset_id, v_it[pg_temp.rnd(1, array_length(v_it, 1))],
                    CASE WHEN a.cat = 'NET' THEN 'NETWORK' ELSE 'HARDWARE' END,
                    CASE WHEN k = n THEN 'HIGH' ELSE 'MEDIUM' END,
                    v_txt || ' (tekrarlayan sorun)', 'Kök neden kesin belirlenemedi', 'Geçici çözüm uygulandı',
                    CASE WHEN k = n AND v_t > v_now - INTERVAL '20 days' THEN 'INVESTIGATING' ELSE 'RESOLVED' END,
                    v_t,
                    CASE WHEN k = n AND v_t > v_now - INTERVAL '20 days' THEN NULL ELSE v_t + make_interval(hours => pg_temp.rnd(2, 48)) END,
                    CASE WHEN k = n AND v_t > v_now - INTERVAL '20 days' THEN NULL ELSE 'Geçici olarak giderildi; tekrar ederse cihaz değişimi önerilir.' END,
                    v_t + make_interval(hours => pg_temp.rnd(2, 48)));
        END LOOP;
    END LOOP;

    -- (c) FAULTY ve RETIRED hedefli cihazlar: arızalı duruma/emekliliğe yol açan arıza
    FOR a IN SELECT * FROM demo_assets WHERE target IN ('FAULTY', 'RETIRED') ORDER BY asset_id LOOP
        v_t := a.end_ts - make_interval(days => pg_temp.rnd(1, 3));
        INSERT INTO fault_records (asset_id, reported_by_id, fault_type, severity, description, cause, action_taken,
                                   status, reported_at, resolved_at, resolution_note, updated_at)
        VALUES (a.asset_id, v_it[pg_temp.rnd(1, array_length(v_it, 1))], 'HARDWARE', 'HIGH',
                CASE a.cat WHEN 'LAP' THEN 'Anakart arızası, cihaz açılmıyor' WHEN 'DSK' THEN 'Güç kaynağı yandı'
                           WHEN 'MON' THEN 'Panel arızası, görüntü yok' WHEN 'PRN' THEN 'Füzer ünitesi arızalı'
                           WHEN 'NET' THEN 'Cihaz açılış döngüsünde kalıyor' ELSE 'Lamba ve güç kartı arızası' END,
                'Yaşa bağlı donanım yıpranması', 'Servis değerlendirmesi yapıldı',
                CASE WHEN a.target = 'RETIRED' THEN 'UNRESOLVED' WHEN random() < 0.5 THEN 'OPEN' ELSE 'INVESTIGATING' END,
                v_t,
                CASE WHEN a.target = 'RETIRED' THEN v_t + INTERVAL '2 days' END,
                CASE WHEN a.target = 'RETIRED' THEN 'Onarım maliyeti cihaz değerini aşıyor; emekliye ayrılması önerildi.' END,
                CASE WHEN a.target = 'RETIRED' THEN v_t + INTERVAL '2 days' ELSE v_t END);
    END LOOP;

    -- -----------------------------------------------------------------
    -- 7. Bakımlar (geçmiş: PLANNED -> IN_PROGRESS -> [WAITING -> IN_PROGRESS] -> COMPLETED)
    --    Her adım ayrı UPDATE: durum geçmişini trigger yazar, cihaz geçici olarak IN_MAINTENANCE olur.
    -- -----------------------------------------------------------------
    CREATE TEMP TABLE demo_maint_plan (asset_id INTEGER, mtype TEXT, sched DATE, fault_id INTEGER, ticket_id INTEGER, kind TEXT)
        ON COMMIT DROP;
    -- Sunucular: 90 günde bir önleyici bakım (son 12 ay)
    INSERT INTO demo_maint_plan
    SELECT da.asset_id, 'PREVENTIVE', current_date - g * 90 - (da.asset_id % 10), NULL, NULL, 'DONE'
      FROM demo_assets da CROSS JOIN generate_series(1, 4) g
     WHERE da.cat = 'SRV' AND da.target <> 'RETIRED';
    -- Yazıcı, ağ, projeksiyon ve bilgisayarların bir kısmı: son 12 ayda 1 önleyici bakım
    INSERT INTO demo_maint_plan
    SELECT da.asset_id, 'PREVENTIVE', current_date - 40 - (da.asset_id * 29) % 300, NULL, NULL, 'DONE'
      FROM demo_assets da
     WHERE da.target NOT IN ('RETIRED') AND (da.cat IN ('PRN', 'NET', 'PRJ') OR (da.cat IN ('LAP', 'DSK') AND da.asset_id % 3 = 0))
       AND da.purchase_ts < v_now - INTERVAL '120 days';
    -- Düzeltici bakım: çözülmüş arızaların bir kısmı (arızaya ve varsa talebe bağlı)
    INSERT INTO demo_maint_plan
    SELECT f.asset_id, 'CORRECTIVE', f.reported_at::DATE + 1, f.fault_id, f.ticket_id, 'DONE'
      FROM fault_records f JOIN demo_assets da ON da.asset_id = f.asset_id
     WHERE f.status = 'RESOLVED' AND f.fault_id % 2 = 0 AND da.target <> 'RETIRED'
       AND f.resolved_at::DATE >= f.reported_at::DATE + 1;
    -- İptal edilenler
    INSERT INTO demo_maint_plan
    SELECT da.asset_id, 'PREVENTIVE', current_date - 60 - da.asset_id % 100, NULL, NULL, 'CANCEL'
      FROM demo_assets da WHERE da.cat IN ('LAP', 'DSK') AND da.target = 'ASSIGNED' AND da.asset_id % 17 = 0;

    FOR r IN SELECT p.*, a2.warranty_start_date AS ws, a2.warranty_end_date AS we, da.end_ts, da.purchase_ts
               FROM demo_maint_plan p JOIN assets a2 ON a2.asset_id = p.asset_id
               JOIN demo_assets da ON da.asset_id = p.asset_id
              WHERE p.sched < current_date - 2 AND p.sched > (da.purchase_ts::DATE + 7) AND p.sched < da.end_ts::DATE - 1
              ORDER BY p.asset_id, p.sched LOOP
        v_itp := v_it[pg_temp.rnd(1, array_length(v_it, 1))];
        v_t := GREATEST((r.sched - pg_temp.rnd(5, 20))::TIMESTAMPTZ + INTERVAL '10 hours',   -- planlandığı an
                        r.purchase_ts + INTERVAL '1 day');
        INSERT INTO maintenance_records (asset_id, ticket_id, fault_id, maintenance_type, status, scheduled_date,
                                         assigned_to_id, description, created_at, updated_at, updated_by_id)
        VALUES (r.asset_id, r.ticket_id, r.fault_id, r.mtype, 'PLANNED', r.sched, v_itp,
                CASE r.mtype WHEN 'PREVENTIVE' THEN 'Periyodik bakım: temizlik, güncelleme ve donanım kontrolü'
                             ELSE 'Arıza onarımı' END,
                LEAST(v_t, r.sched::TIMESTAMPTZ), LEAST(v_t, r.sched::TIMESTAMPTZ), v_itp)
        RETURNING maintenance_id INTO v_id;

        IF r.kind = 'CANCEL' THEN
            UPDATE maintenance_records SET status = 'CANCELLED', updated_by_id = v_itp,
                   description = 'Kullanıcı izinde olduğu için iptal edildi; bir sonraki döneme kaydırıldı.',
                   updated_at = r.sched::TIMESTAMPTZ - INTERVAL '1 day' + INTERVAL '16 hours'
             WHERE maintenance_id = v_id;
            CONTINUE;
        END IF;
        UPDATE maintenance_records SET status = 'IN_PROGRESS', started_date = r.sched, updated_by_id = v_itp,
               updated_at = r.sched::TIMESTAMPTZ + INTERVAL '9 hours 30 minutes'
         WHERE maintenance_id = v_id;
        v_d := r.sched + CASE r.mtype WHEN 'PREVENTIVE' THEN 0 ELSE pg_temp.rnd(0, 3) END;
        IF r.mtype = 'CORRECTIVE' AND r.sched < current_date - 10 AND random() < 0.4 THEN   -- parça bekleme
            UPDATE maintenance_records SET status = 'WAITING', updated_by_id = v_itp,
                   updated_at = r.sched::TIMESTAMPTZ + INTERVAL '14 hours'
             WHERE maintenance_id = v_id;
            v_d := v_d + pg_temp.rnd(2, 7);
            UPDATE maintenance_records SET status = 'IN_PROGRESS', updated_by_id = v_itp,
                   updated_at = v_d::TIMESTAMPTZ + INTERVAL '10 hours'
             WHERE maintenance_id = v_id;
        END IF;
        v_d := LEAST(v_d, current_date - 1);
        -- Maliyet: garanti içindeyse 0 TL (garanti kapsamı), değilse türe göre değişken
        v_cov := r.ws IS NOT NULL AND v_d BETWEEN r.ws AND r.we AND r.mtype = 'CORRECTIVE';
        v_cost := CASE WHEN v_cov THEN 0
                       WHEN r.mtype = 'PREVENTIVE' THEN (ARRAY[0, 350, 600, 850, 1200, 2500])[pg_temp.rnd(1, 6)]
                       ELSE (ARRAY[750, 1400, 2200, 3600, 4800, 6500, 9800, 14500])[pg_temp.rnd(1, 8)] END;
        UPDATE maintenance_records SET status = 'COMPLETED', completed_date = v_d, cost = v_cost, covered_by_warranty = v_cov,
               service_provider = CASE WHEN r.mtype = 'CORRECTIVE' AND random() < 0.4 THEN 'Bilge Teknik Servis Ltd.' END,
               parts_replaced = CASE WHEN r.mtype = 'CORRECTIVE' THEN pg_temp.pick(ARRAY['Fan', 'SSD 512 GB', 'Batarya',
                                     'Klavye', 'Güç adaptörü', 'Ekran kablosu', 'RAM 8 GB', NULL])
                                     WHEN r.mtype = 'PREVENTIVE' AND v_cost >= 1200 THEN 'Termal macun, filtre' END,
               description = CASE r.mtype WHEN 'PREVENTIVE' THEN 'Periyodik bakım tamamlandı: iç temizlik, sürücü ve BIOS güncellemesi, disk sağlık kontrolü.'
                                          ELSE 'Arızalı parça değiştirildi, testler başarılı.' END,
               updated_by_id = v_itp, updated_at = v_d::TIMESTAMPTZ + INTERVAL '16 hours'
         WHERE maintenance_id = v_id;
    END LOOP;

    -- Gecikmiş (tarihi geçmiş ama başlamamış) ve yaklaşan planlı bakımlar
    FOR a IN SELECT da.*, row_number() OVER (ORDER BY da.cat, da.asset_id) AS rn
               FROM demo_assets da WHERE da.target IN ('AVAILABLE', 'ASSIGNED') AND da.cat IN ('PRN', 'NET', 'SRV', 'DSK', 'PRJ')
                AND NOT EXISTS (SELECT 1 FROM maintenance_records m WHERE m.asset_id = da.asset_id AND m.scheduled_date > current_date - 20)
              ORDER BY da.cat, da.asset_id LOOP
        EXIT WHEN a.rn > 16;
        v_itp := v_it[pg_temp.rnd(1, array_length(v_it, 1))];
        v_d := CASE WHEN a.rn <= 6 THEN current_date - pg_temp.rnd(4, 45)       -- 6 gecikmiş
                    ELSE current_date + pg_temp.rnd(2, 60) END;                 -- 10 yaklaşan
        v_t := LEAST((v_d - 30)::TIMESTAMPTZ + INTERVAL '10 hours', v_now - INTERVAL '1 day');
        INSERT INTO maintenance_records (asset_id, maintenance_type, status, scheduled_date, assigned_to_id, description,
                                         created_at, updated_at, updated_by_id)
        VALUES (a.asset_id, 'PREVENTIVE', 'PLANNED', v_d, CASE WHEN a.rn % 4 = 0 THEN NULL ELSE v_itp END,
                'Periyodik bakım: temizlik, güncelleme ve donanım kontrolü', v_t, v_t, v_itp);
    END LOOP;

    -- -----------------------------------------------------------------
    -- 8. Garanti servis kayıtları (garanti süresi içinde gönderilenler + garanti dışı/reddedilen)
    -- -----------------------------------------------------------------
    i := 0;
    FOR a IN SELECT da.asset_id, s.warranty_start_date AS ws, s.warranty_end_date AS we, da.cat
               FROM demo_assets da JOIN assets s ON s.asset_id = da.asset_id
              WHERE da.target IN ('ASSIGNED', 'AVAILABLE') AND s.warranty_end_date > current_date - 300
                AND s.warranty_start_date < current_date - 30
              ORDER BY (s.warranty_end_date >= current_date + 10) DESC, (da.asset_id * 31) % 97 LIMIT 14 LOOP
        i := i + 1;
        v_d := GREATEST(a.ws, current_date - 330) + pg_temp.rnd(0, LEAST(a.we, current_date - 1) - GREATEST(a.ws, current_date - 330));
        IF i <= 2 THEN v_d := LEAST(a.we, current_date - pg_temp.rnd(1, 8)); END IF;   -- serviste olanlar
        INSERT INTO warranty_service_records (asset_id, supplier_id, sent_date, returned_date, status, covered_by_warranty,
                                              cost, issue_description, result_note, created_by_id, created_at)
        VALUES (a.asset_id,
                (SELECT supplier_id FROM suppliers WHERE name = CASE WHEN i % 2 = 0 THEN 'Bilge Teknik Servis Ltd.' ELSE 'Anadolu Bilişim Ltd.' END),
                v_d,
                CASE WHEN i <= 2 THEN NULL ELSE LEAST(v_d + pg_temp.rnd(4, 18), current_date) END,
                CASE WHEN i <= 2 THEN 'SENT' WHEN i IN (5, 11) THEN 'REJECTED' ELSE 'COMPLETED' END,
                i NOT IN (5, 11),
                CASE WHEN i IN (5, 11) THEN (ARRAY[1800, 3200])[1 + i % 2] END,
                CASE a.cat WHEN 'LAP' THEN pg_temp.pick(ARRAY['Ekran paneli arızası', 'Anakart şarj devresi arızası', 'Klavye ve touchpad yanıt vermiyor'])
                           WHEN 'MON' THEN 'Panelde dikey çizgiler' WHEN 'PRN' THEN 'Kağıt besleme ünitesi arızası'
                           ELSE 'Cihaz açılmıyor, üretici servisine gönderildi' END,
                CASE WHEN i <= 2 THEN NULL
                     WHEN i IN (5, 11) THEN 'Sıvı teması tespit edildi; garanti kapsamı dışında ücretli onarıldı.'
                     ELSE 'Garanti kapsamında parça değişimi yapıldı.' END,
                v_it[pg_temp.rnd(1, array_length(v_it, 1))], v_d::TIMESTAMPTZ + INTERVAL '11 hours');
    END LOOP;

    -- -----------------------------------------------------------------
    -- 9. Son durumlar: FAULTY (elle işaretleme) ve RETIRED (emekliye ayırma)
    -- -----------------------------------------------------------------
    UPDATE assets s SET status = 'FAULTY', physical_condition = 'DAMAGED',
           notes = 'Arıza kaydı açık; onarım/servis kararı bekleniyor.'
      FROM demo_assets da WHERE da.asset_id = s.asset_id AND da.target = 'FAULTY';

    FOR a IN SELECT * FROM demo_assets WHERE target = 'RETIRED' ORDER BY asset_id LOOP
        INSERT INTO asset_location_history (asset_id, building, floor, room, valid_from, changed_by_id, note)
        VALUES (a.asset_id, 'Depo Binası', 'Zemin', 'Hurda / Emekli Cihaz Alanı', a.end_ts + INTERVAL '1 day',
                v_admin_emp, 'Emekliye ayrıldı');
        UPDATE assets SET status = 'RETIRED', physical_condition = 'POOR',
               notes = 'Ekonomik ömrünü tamamladı; onarım maliyeti cihaz değerini aşıyor.'
         WHERE asset_id = a.asset_id;
    END LOOP;

    -- -----------------------------------------------------------------
    -- 10. Şu an süren bakımlar (cihaz trigger ile IN_MAINTENANCE olur)
    -- -----------------------------------------------------------------
    FOR a IN SELECT * FROM demo_assets WHERE target IN ('MAINT_ASSIGNED', 'MAINT_FREE') ORDER BY asset_id LOOP
        v_itp := v_it[pg_temp.rnd(1, array_length(v_it, 1))];
        v_d := current_date - pg_temp.rnd(1, 9);
        INSERT INTO fault_records (asset_id, reported_by_id, fault_type, severity, description, status, reported_at, updated_at)
        VALUES (a.asset_id, v_itp, 'HARDWARE', 'MEDIUM',
                CASE a.cat WHEN 'SRV' THEN 'RAID diskinde uyarı (degraded)' WHEN 'PRN' THEN 'Baskı kalitesi bozuk, drum ünitesi'
                           ELSE 'Cihaz sık sık donuyor, disk testi gerekiyor' END,
                'INVESTIGATING', (v_d - 1)::TIMESTAMPTZ + INTERVAL '11 hours', (v_d - 1)::TIMESTAMPTZ + INTERVAL '11 hours')
        RETURNING fault_id INTO v_id;
        INSERT INTO maintenance_records (asset_id, fault_id, maintenance_type, status, scheduled_date, assigned_to_id,
                                         description, created_at, updated_at, updated_by_id)
        VALUES (a.asset_id, v_id, 'CORRECTIVE', 'PLANNED', v_d, v_itp, 'Arıza tespiti ve onarım',
                (v_d - 1)::TIMESTAMPTZ + INTERVAL '12 hours', (v_d - 1)::TIMESTAMPTZ + INTERVAL '12 hours', v_itp)
        RETURNING maintenance_id INTO n;
        UPDATE maintenance_records SET status = 'IN_PROGRESS', started_date = v_d, updated_by_id = v_itp,
               updated_at = v_d::TIMESTAMPTZ + INTERVAL '9 hours 45 minutes'
         WHERE maintenance_id = n;
        IF a.asset_id % 2 = 0 THEN
            UPDATE maintenance_records SET status = 'WAITING', updated_by_id = v_itp,
                   description = 'Arıza tespit edildi; yedek parça bekleniyor',
                   updated_at = LEAST(v_d::TIMESTAMPTZ + INTERVAL '15 hours', v_now - INTERVAL '1 hour')
             WHERE maintenance_id = n;
        END IF;
    END LOOP;

    -- -----------------------------------------------------------------
    -- 11. İşten ayrılan 4 çalışan (aktif zimmeti yok; trigger hesabı DISABLED yapar)
    -- -----------------------------------------------------------------
    UPDATE employees SET is_active = false, updated_at = v_now - make_interval(days => 5 + employee_id % 40)
     WHERE employee_id = ANY (v_leavers)
       AND NOT EXISTS (SELECT 1 FROM assignments s WHERE s.employee_id = employees.employee_id AND s.returned_at IS NULL);

    -- -----------------------------------------------------------------
    -- 12. Bildirimler: trigger'ların bu betikte ürettiği bildirimler olay tarihine çekilir ve
    --     3 günden eskiyse okundu yapılır (ck_notifications_read: is_read <=> read_at dolu).
    --     Eski bildirimler (betik öncesi) değişmez: notification_id > v_first_notif.
    -- -----------------------------------------------------------------
    UPDATE notifications nt SET created_at = s.assigned_at
      FROM assignments s
     WHERE nt.notification_id > v_first_notif AND nt.dedup_key = 'ASSET_ASSIGNED:' || s.assignment_id;
    UPDATE notifications SET created_at = to_timestamp(split_part(dedup_key, ':', 3), 'YYYYMMDDHH24MISSUS')
     WHERE notification_id > v_first_notif AND dedup_key LIKE 'TICKET_ASSIGNED:%';
    UPDATE notifications SET created_at = to_timestamp(split_part(dedup_key, ':', 4), 'YYYYMMDDHH24MISSUS')
     WHERE notification_id > v_first_notif AND dedup_key LIKE 'TICKET_STATUS:%';
    UPDATE notifications SET is_read = true,
           read_at = LEAST(created_at + make_interval(mins => pg_temp.rnd(5, 600)), v_now)
     WHERE notification_id > v_first_notif AND created_at < v_now - INTERVAL '3 days';

    RAISE NOTICE 'Demo verisi eklendi.';
END $demo$;

-- ---------------------------------------------------------------------
-- Değişmezler (I1-I5) ve tüm ertelenmiş kontroller ŞİMDİ denetlensin (hata varsa COMMIT'e gelmeden durur)
-- ---------------------------------------------------------------------
SET CONSTRAINTS ALL IMMEDIATE;

-- Hangi tabloya kaç satır eklendi?
SELECT b.table_name AS tablo, b.row_count AS once, a.row_count AS sonra, a.row_count - b.row_count AS eklenen
  FROM demo_counts_before b JOIN pg_temp.row_counts() a USING (table_name)
 ORDER BY b.table_name;

\if :{?dry_run}
    \echo 'KURU DENEME: transaction açık bırakıldı; kontrollerden sonra ROLLBACK yapın.'
\else
    COMMIT;
\endif
