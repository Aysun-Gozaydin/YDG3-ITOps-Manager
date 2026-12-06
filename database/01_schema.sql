-- =====================================================================
-- ITOps Manager | Vize veritabanı (v4) | 01_schema.sql
-- 22 tablo: Primary Key / Foreign Key / UNIQUE / CHECK / NOT NULL kısıtları.
-- Hedef: PostgreSQL 14+ (PostgreSQL 16'da test edildi). Boş bir veritabanında çalıştırılır.
-- Çalıştırma sırası:
--   01_schema.sql -> 02_indexes.sql -> 03_views.sql -> 04_functions.sql
--   -> 05_triggers.sql -> 06_sample_data.sql (isteğe bağlı)
--
-- İsimlendirme: tablo/sütun İngilizce snake_case (tablolar çoğul); kısıtlar pk_/fk_/uq_/ck_;
-- durum değerleri UPPER_SNAKE_CASE. Yorumlar Türkçedir.
-- Silme politikası: her FK ON DELETE RESTRICT (v3'teki tek CASCADE kaldırıldı: geçmiş silinmez).
-- Tablo sırası FK bağımlılıklarına göredir.
-- Not: Tablolar arası kurallar (cihaz durumu tutarlılığı, IT personeli kontrolü vb.)
--      CHECK ile yazılamadığı için 05_triggers.sql içindedir.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1. departments
-- ---------------------------------------------------------------------
CREATE TABLE departments (
    department_id INTEGER GENERATED ALWAYS AS IDENTITY,
    name          VARCHAR(100) NOT NULL,
    description   VARCHAR(255),
    is_active     BOOLEAN      NOT NULL DEFAULT true,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_departments      PRIMARY KEY (department_id),
    CONSTRAINT uq_departments_name UNIQUE (name),
    CONSTRAINT ck_departments_not_blank CHECK (name ~ '[^[:space:]]')
);


-- ---------------------------------------------------------------------
-- 2. employees : tüm çalışanlar (IT personeli de bir çalışandır).
-- Kim IT personeli? -> users.role = 'IT_STAFF' (v3'teki is_it_staff kaldırıldı).
-- İşten ayrılan silinmez: is_active = false.
-- ---------------------------------------------------------------------
CREATE TABLE employees (
    employee_id   INTEGER GENERATED ALWAYS AS IDENTITY,
    department_id INTEGER      NOT NULL,
    first_name    VARCHAR(100) NOT NULL,
    last_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    phone         VARCHAR(30),
    job_title     VARCHAR(100),
    hire_date     DATE         NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT true,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),   -- trigger ile güncellenir

    CONSTRAINT pk_employees       PRIMARY KEY (employee_id),
    CONSTRAINT uq_employees_email UNIQUE (email),
    -- Türkçe locale tuzağı: lower('INFO@X.COM') = 'ınfo@x.com'. Bu yüzden e-posta
    -- Service katmanında toLowerCase(Locale.ROOT) ile küçültülüp CHECK ile doğrulanır.
    CONSTRAINT ck_employees_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_employees_not_blank
        CHECK (first_name ~ '[^[:space:]]' AND last_name ~ '[^[:space:]]' AND email ~ '[^[:space:]]'),
    CONSTRAINT fk_employees_department
        FOREIGN KEY (department_id) REFERENCES departments (department_id)
        ON DELETE RESTRICT
);


-- ---------------------------------------------------------------------
-- 3. users : giriş hesabı + ROL (ayrı roles tablosu yok; 3 sabit rol).
-- Giriş adı = employees.email. Çalışan başına en fazla 1 hesap (UNIQUE employee_id).
-- Hesap onayı akışı: PENDING -> ACTIVE (onaylayan approved_by_id) -> DISABLED.
-- ---------------------------------------------------------------------
CREATE TABLE users (
    user_id                     INTEGER GENERATED ALWAYS AS IDENTITY,
    employee_id                 INTEGER      NOT NULL,
    password_hash               VARCHAR(100) NOT NULL,
    role                        VARCHAR(20)  NOT NULL DEFAULT 'EMPLOYEE',
    account_status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    must_change_password        BOOLEAN      NOT NULL DEFAULT false,
    failed_login_attempts       INTEGER      NOT NULL DEFAULT 0,
    locked_until                TIMESTAMPTZ,
    last_login_at               TIMESTAMPTZ,
    password_reset_requested_at TIMESTAMPTZ,
    approved_by_id              INTEGER,
    approved_at                 TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_users          PRIMARY KEY (user_id),
    CONSTRAINT uq_users_employee UNIQUE (employee_id),
    CONSTRAINT fk_users_employee
        FOREIGN KEY (employee_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_users_approved_by
        FOREIGN KEY (approved_by_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'IT_STAFF', 'EMPLOYEE')),
    CONSTRAINT ck_users_account_status CHECK (account_status IN ('PENDING', 'ACTIVE', 'DISABLED')),
    -- Düz metin parola yanlışlıkla yazılamasın: bcrypt biçimi ($2a/$2b/$2y$, maliyet, 53 karakter)
    CONSTRAINT ck_users_password_bcrypt
        CHECK (password_hash ~ '^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$'),
    CONSTRAINT ck_users_failed_attempts CHECK (failed_login_attempts >= 0),
    CONSTRAINT ck_users_approval_pair CHECK ((approved_by_id IS NULL) = (approved_at IS NULL))
);


-- ---------------------------------------------------------------------
-- 4. suppliers
-- ---------------------------------------------------------------------
CREATE TABLE suppliers (
    supplier_id  INTEGER GENERATED ALWAYS AS IDENTITY,
    name         VARCHAR(150) NOT NULL,
    contact_name VARCHAR(100),
    phone        VARCHAR(30),
    email        VARCHAR(255),
    address      VARCHAR(255),
    is_active    BOOLEAN      NOT NULL DEFAULT true,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_suppliers      PRIMARY KEY (supplier_id),
    CONSTRAINT uq_suppliers_name UNIQUE (name),
    CONSTRAINT ck_suppliers_not_blank CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT ck_suppliers_email_lowercase CHECK (email IS NULL OR email = lower(email))
);


-- ---------------------------------------------------------------------
-- 5. purchases : satın alma (fatura) başlığı. Bir satın alma -> birden fazla cihaz
-- (assets.purchase_id). Toplam tutar saklanmaz; cihaz fiyatlarından hesaplanır (türetilmiş veri).
-- ---------------------------------------------------------------------
CREATE TABLE purchases (
    purchase_id    INTEGER GENERATED ALWAYS AS IDENTITY,
    supplier_id    INTEGER      NOT NULL,
    invoice_number VARCHAR(50)  NOT NULL,
    purchase_date  DATE         NOT NULL,
    notes          VARCHAR(255),
    created_by_id  INTEGER      NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_purchases PRIMARY KEY (purchase_id),
    CONSTRAINT uq_purchases_supplier_invoice UNIQUE (supplier_id, invoice_number),
    CONSTRAINT fk_purchases_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers (supplier_id) ON DELETE RESTRICT,
    CONSTRAINT fk_purchases_created_by
        FOREIGN KEY (created_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_purchases_not_blank CHECK (invoice_number ~ '[^[:space:]]')
);


-- ---------------------------------------------------------------------
-- 6. asset_categories : cihaz türü + hangi teknik özellik tablosunu kullandığı (spec_type)
-- ---------------------------------------------------------------------
CREATE TABLE asset_categories (
    category_id               INTEGER GENERATED ALWAYS AS IDENTITY,
    name                      VARCHAR(100) NOT NULL,
    spec_type                 VARCHAR(20)  NOT NULL DEFAULT 'NONE',
    maintenance_interval_days INTEGER,    -- NULL = periyodik bakım yok

    CONSTRAINT pk_asset_categories      PRIMARY KEY (category_id),
    CONSTRAINT uq_asset_categories_name UNIQUE (name),
    -- assets tablosundaki bileşik FK'nin hedefi
    CONSTRAINT uq_asset_categories_id_spec UNIQUE (category_id, spec_type),
    CONSTRAINT ck_asset_categories_not_blank CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT ck_asset_categories_spec_type
        CHECK (spec_type IN ('COMPUTER', 'PRINTER', 'NETWORK', 'MONITOR', 'NONE')),
    CONSTRAINT ck_asset_categories_interval
        CHECK (maintenance_interval_days IS NULL OR maintenance_interval_days > 0)
);


-- ---------------------------------------------------------------------
-- 7. assets : ortak envanter kartı
-- status (5 değer) SAKLANIR (v3'teki ACTIVE/RETIRED modelinin yerine; bkz. docs).
--   Tutarlılık kuralları 05_triggers.sql içindeki ertelenmiş (deferred) constraint trigger ile
--   ve zimmet/bakım trigger'larıyla otomatik senkron tutulur.
-- department_id: yalnızca ORTAK cihazlarda dolu (aktif zimmeti OLMAMALI). Kişisel cihazda NULL.
-- spec_type: kategorinin spec_type değerinin kopyası; bileşik FK ile kategoriyle tutarlı
--   olması garanti edilir. Teknik özellik tablosu bu sütun üzerinden doğru türe bağlanır.
-- ---------------------------------------------------------------------
CREATE TABLE assets (
    asset_id            INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_tag           VARCHAR(30)   NOT NULL,
    category_id         INTEGER       NOT NULL,
    spec_type           VARCHAR(20)   NOT NULL,
    department_id       INTEGER,
    purchase_id         INTEGER,
    brand               VARCHAR(100)  NOT NULL,
    model               VARCHAR(100)  NOT NULL,
    serial_number       VARCHAR(100),
    purchase_price      NUMERIC(12,2),
    warranty_start_date DATE,
    warranty_end_date   DATE,
    physical_condition  VARCHAR(20)   NOT NULL DEFAULT 'GOOD',
    status              VARCHAR(20)   NOT NULL DEFAULT 'AVAILABLE',
    notes               TEXT,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT pk_assets           PRIMARY KEY (asset_id),
    CONSTRAINT uq_assets_asset_tag UNIQUE (asset_tag),
    CONSTRAINT uq_assets_serial    UNIQUE (serial_number),   -- NULL birden fazla olabilir
    -- spec tablolarındaki bileşik FK'nin hedefi
    CONSTRAINT uq_assets_id_spec   UNIQUE (asset_id, spec_type),
    CONSTRAINT fk_assets_category
        FOREIGN KEY (category_id, spec_type) REFERENCES asset_categories (category_id, spec_type)
        ON DELETE RESTRICT,
    CONSTRAINT fk_assets_department
        FOREIGN KEY (department_id) REFERENCES departments (department_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assets_purchase
        FOREIGN KEY (purchase_id) REFERENCES purchases (purchase_id) ON DELETE RESTRICT,
    CONSTRAINT ck_assets_not_blank
        CHECK (asset_tag ~ '[^[:space:]]' AND brand ~ '[^[:space:]]' AND model ~ '[^[:space:]]'
               AND (serial_number IS NULL OR serial_number ~ '[^[:space:]]')),
    CONSTRAINT ck_assets_status
        CHECK (status IN ('AVAILABLE', 'ASSIGNED', 'IN_MAINTENANCE', 'FAULTY', 'RETIRED')),
    CONSTRAINT ck_assets_condition
        CHECK (physical_condition IN ('NEW', 'GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_assets_price CHECK (purchase_price IS NULL OR purchase_price >= 0),
    -- Garanti başlangıç ve bitişi ya birlikte vardır ya da hiç yoktur
    CONSTRAINT ck_assets_warranty_pair
        CHECK ((warranty_start_date IS NULL) = (warranty_end_date IS NULL)),
    CONSTRAINT ck_assets_warranty_order
        CHECK (warranty_end_date IS NULL OR warranty_end_date >= warranty_start_date)
);


-- ---------------------------------------------------------------------
-- 8-11. Cihaz türüne özel teknik özellik tabloları (supertype/subtype).
-- PK = asset_id (1:0..1). (asset_id, spec_type) bileşik FK'si sayesinde örneğin bir
-- yazıcı cihazına bilgisayar özelliği eklenemez (spec_type sabit CHECK ile kilitli).
-- ---------------------------------------------------------------------
CREATE TABLE computer_specs (
    asset_id      INTEGER     NOT NULL,
    spec_type     VARCHAR(20) NOT NULL DEFAULT 'COMPUTER',
    computer_kind VARCHAR(20) NOT NULL,
    cpu           VARCHAR(100),
    ram_gb        INTEGER,
    storage_gb    INTEGER,
    storage_type  VARCHAR(10),
    os_name       VARCHAR(50),
    os_version    VARCHAR(50),

    CONSTRAINT pk_computer_specs PRIMARY KEY (asset_id),
    CONSTRAINT fk_computer_specs_asset
        FOREIGN KEY (asset_id, spec_type) REFERENCES assets (asset_id, spec_type) ON DELETE RESTRICT,
    CONSTRAINT ck_computer_specs_type CHECK (spec_type = 'COMPUTER'),
    CONSTRAINT ck_computer_specs_kind CHECK (computer_kind IN ('LAPTOP', 'DESKTOP', 'SERVER')),
    CONSTRAINT ck_computer_specs_ram CHECK (ram_gb IS NULL OR ram_gb > 0),
    CONSTRAINT ck_computer_specs_storage CHECK (storage_gb IS NULL OR storage_gb > 0),
    CONSTRAINT ck_computer_specs_storage_type
        CHECK (storage_type IS NULL OR storage_type IN ('HDD', 'SSD', 'NVME'))
);

CREATE TABLE printer_specs (
    asset_id     INTEGER     NOT NULL,
    spec_type    VARCHAR(20) NOT NULL DEFAULT 'PRINTER',
    printer_type VARCHAR(20) NOT NULL,
    is_color     BOOLEAN     NOT NULL DEFAULT false,
    is_duplex    BOOLEAN     NOT NULL DEFAULT false,
    ip_address   INET,

    CONSTRAINT pk_printer_specs PRIMARY KEY (asset_id),
    CONSTRAINT fk_printer_specs_asset
        FOREIGN KEY (asset_id, spec_type) REFERENCES assets (asset_id, spec_type) ON DELETE RESTRICT,
    CONSTRAINT ck_printer_specs_type CHECK (spec_type = 'PRINTER'),
    CONSTRAINT ck_printer_specs_printer_type
        CHECK (printer_type IN ('LASER', 'INKJET', 'DOT_MATRIX', 'MULTIFUNCTION'))
);

CREATE TABLE network_device_specs (
    asset_id         INTEGER     NOT NULL,
    spec_type        VARCHAR(20) NOT NULL DEFAULT 'NETWORK',
    device_type      VARCHAR(20) NOT NULL,
    port_count       INTEGER,
    ip_address       INET,
    mac_address      MACADDR,
    firmware_version VARCHAR(50),

    CONSTRAINT pk_network_device_specs PRIMARY KEY (asset_id),
    CONSTRAINT fk_network_device_specs_asset
        FOREIGN KEY (asset_id, spec_type) REFERENCES assets (asset_id, spec_type) ON DELETE RESTRICT,
    CONSTRAINT ck_network_device_specs_type CHECK (spec_type = 'NETWORK'),
    CONSTRAINT ck_network_device_specs_device_type
        CHECK (device_type IN ('SWITCH', 'ROUTER', 'ACCESS_POINT', 'FIREWALL')),
    CONSTRAINT ck_network_device_specs_ports CHECK (port_count IS NULL OR port_count > 0)
);

CREATE TABLE monitor_specs (
    asset_id         INTEGER      NOT NULL,
    spec_type        VARCHAR(20)  NOT NULL DEFAULT 'MONITOR',
    screen_size_inch NUMERIC(4,1) NOT NULL,
    resolution       VARCHAR(20),
    panel_type       VARCHAR(10),

    CONSTRAINT pk_monitor_specs PRIMARY KEY (asset_id),
    CONSTRAINT fk_monitor_specs_asset
        FOREIGN KEY (asset_id, spec_type) REFERENCES assets (asset_id, spec_type) ON DELETE RESTRICT,
    CONSTRAINT ck_monitor_specs_type CHECK (spec_type = 'MONITOR'),
    CONSTRAINT ck_monitor_specs_size CHECK (screen_size_inch > 0),
    CONSTRAINT ck_monitor_specs_panel
        CHECK (panel_type IS NULL OR panel_type IN ('IPS', 'VA', 'TN', 'OLED'))
);


-- ---------------------------------------------------------------------
-- 12. asset_location_history : konum geçmişi (yalnızca eklenir; tek istisna valid_to kapatma)
-- Güncel konum = valid_to IS NULL (02_indexes.sql: cihaz başına en fazla 1 satır).
-- Yeni konum eklenince önceki otomatik kapanır (trigger).
-- ---------------------------------------------------------------------
CREATE TABLE asset_location_history (
    location_id   INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_id      INTEGER      NOT NULL,
    building      VARCHAR(100) NOT NULL,    -- bina (veya 'BT Deposu' gibi depo adı)
    floor         VARCHAR(20),              -- kat (ör. 'Zemin', '2')
    room          VARCHAR(50),              -- oda / bölüm
    valid_from    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    valid_to      TIMESTAMPTZ,
    changed_by_id INTEGER      NOT NULL,
    note          VARCHAR(255),

    CONSTRAINT pk_asset_location_history PRIMARY KEY (location_id),
    CONSTRAINT fk_location_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_location_changed_by
        FOREIGN KEY (changed_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_location_not_blank CHECK (building ~ '[^[:space:]]'),
    CONSTRAINT ck_location_period CHECK (valid_to IS NULL OR valid_to >= valid_from)
);


-- ---------------------------------------------------------------------
-- 13. assignments : zimmet + iade (olay kaydı). returned_at IS NULL = aktif zimmet.
-- Aynı cihazda tek aktif zimmet: 02_indexes.sql partial unique index.
-- İade alanları ya hep birlikte dolu ya hep boş. Hasarlı iadede açıklama zorunlu.
-- return_type: RETURN = depoya iade, TRANSFER = başka çalışana devir için iade.
-- ---------------------------------------------------------------------
CREATE TABLE assignments (
    assignment_id      INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_id           INTEGER      NOT NULL,
    employee_id        INTEGER      NOT NULL,
    assigned_by_id     INTEGER      NOT NULL,
    assigned_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    delivery_condition VARCHAR(20)  NOT NULL DEFAULT 'GOOD',
    acknowledged_at    TIMESTAMPTZ,            -- çalışanın teslim aldığını onayladığı an
    returned_at        TIMESTAMPTZ,
    returned_by_id     INTEGER,                -- iadeyi kaydeden personel
    return_type        VARCHAR(20),
    return_condition   VARCHAR(20),
    damage_description VARCHAR(500),
    notes              VARCHAR(255),

    CONSTRAINT pk_assignments PRIMARY KEY (assignment_id),
    CONSTRAINT fk_assignments_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignments_employee
        FOREIGN KEY (employee_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignments_assigned_by
        FOREIGN KEY (assigned_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignments_returned_by
        FOREIGN KEY (returned_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_assignments_delivery_condition
        CHECK (delivery_condition IN ('NEW', 'GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_assignments_return_type
        CHECK (return_type IS NULL OR return_type IN ('RETURN', 'TRANSFER')),
    CONSTRAINT ck_assignments_return_condition
        CHECK (return_condition IS NULL OR return_condition IN ('NEW', 'GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_assignments_dates CHECK (returned_at IS NULL OR returned_at >= assigned_at),
    CONSTRAINT ck_assignments_ack
        CHECK (acknowledged_at IS NULL OR acknowledged_at >= assigned_at),
    -- İade bilgileri ya hep dolu ya hep boş (yarım iade kaydı olamaz)
    CONSTRAINT ck_assignments_return_all_or_none
        CHECK ((returned_at IS NULL AND returned_by_id IS NULL AND return_type IS NULL
                AND return_condition IS NULL AND damage_description IS NULL)
            OR (returned_at IS NOT NULL AND returned_by_id IS NOT NULL AND return_type IS NOT NULL
                AND return_condition IS NOT NULL)),
    CONSTRAINT ck_assignments_damage_required
        CHECK (return_condition IS DISTINCT FROM 'DAMAGED'
               OR (damage_description IS NOT NULL AND damage_description ~ '[^[:space:]]'))
);


-- ---------------------------------------------------------------------
-- 14. support_tickets : destek talebi (mevcut durum burada, geçmiş ticket_status_history'de)
-- asset_id NULL olabilir (cihaza bağlı olmayan talep).
-- Geçerli durum geçişleri ve atanan kişinin IT personeli olması: 05_triggers.sql.
-- Talep yeniden açılmaz (spec): CLOSED sonlu durumdur.
-- ---------------------------------------------------------------------
CREATE TABLE support_tickets (
    ticket_id       INTEGER GENERATED ALWAYS AS IDENTITY,
    requester_id    INTEGER      NOT NULL,
    asset_id        INTEGER,
    assigned_to_id  INTEGER,
    ticket_type     VARCHAR(20)  NOT NULL,
    category        VARCHAR(20)  NOT NULL DEFAULT 'OTHER',
    title           VARCHAR(200) NOT NULL,
    description     TEXT,
    priority        VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM',
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    resolution_note VARCHAR(1000),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resolved_at     TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by_id   INTEGER      NOT NULL,   -- son değişikliği yapan; durum geçmişi bundan yazılır

    CONSTRAINT pk_support_tickets PRIMARY KEY (ticket_id),
    -- arıza/bakım kayıtlarındaki bileşik FK'nin hedefi
    CONSTRAINT uq_tickets_id_asset UNIQUE (ticket_id, asset_id),
    CONSTRAINT fk_tickets_requester
        FOREIGN KEY (requester_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_tickets_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_tickets_assignee
        FOREIGN KEY (assigned_to_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_tickets_updated_by
        FOREIGN KEY (updated_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_tickets_not_blank CHECK (title ~ '[^[:space:]]'),
    CONSTRAINT ck_tickets_type CHECK (ticket_type IN ('INCIDENT', 'REQUEST')),
    CONSTRAINT ck_tickets_category CHECK (category IN ('HARDWARE', 'SOFTWARE', 'NETWORK', 'OTHER')),
    CONSTRAINT ck_tickets_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_tickets_status
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED')),
    CONSTRAINT ck_tickets_resolved_order CHECK (resolved_at IS NULL OR resolved_at >= created_at),
    CONSTRAINT ck_tickets_resolved_consistency
        CHECK ((status IN ('RESOLVED', 'CLOSED')) = (resolved_at IS NOT NULL)),
    -- Çözüm/kapanış notu RESOLVED ve CLOSED için zorunlu
    CONSTRAINT ck_tickets_resolution_note
        CHECK (status NOT IN ('RESOLVED', 'CLOSED')
               OR (resolution_note IS NOT NULL AND resolution_note ~ '[^[:space:]]')),
    -- Üzerinde çalışılan / beklenen talebin sahibi olmalı
    CONSTRAINT ck_tickets_assignee_required
        CHECK (status NOT IN ('IN_PROGRESS', 'WAITING') OR assigned_to_id IS NOT NULL)
);


-- ---------------------------------------------------------------------
-- 15. ticket_comments
-- ---------------------------------------------------------------------
CREATE TABLE ticket_comments (
    comment_id BIGINT GENERATED ALWAYS AS IDENTITY,
    ticket_id  INTEGER       NOT NULL,
    author_id  INTEGER       NOT NULL,
    body       VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT pk_ticket_comments PRIMARY KEY (comment_id),
    CONSTRAINT fk_comments_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (ticket_id) ON DELETE RESTRICT,
    CONSTRAINT fk_comments_author
        FOREIGN KEY (author_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_comments_not_blank CHECK (body ~ '[^[:space:]]')
);


-- ---------------------------------------------------------------------
-- 16. ticket_status_history : yalnızca eklenir. Satırlar trigger ile yazılır
-- (talep açılışı NULL -> OPEN dahil), böylece tek işlemde tutarlılık garantilidir.
-- ---------------------------------------------------------------------
CREATE TABLE ticket_status_history (
    history_id    BIGINT GENERATED ALWAYS AS IDENTITY,
    ticket_id     INTEGER     NOT NULL,
    old_status    VARCHAR(20),
    new_status    VARCHAR(20) NOT NULL,
    changed_by_id INTEGER     NOT NULL,
    changed_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_ticket_status_history PRIMARY KEY (history_id),
    CONSTRAINT fk_ticket_history_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (ticket_id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_history_changed_by
        FOREIGN KEY (changed_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_ticket_history_old
        CHECK (old_status IN ('OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED')),
    CONSTRAINT ck_ticket_history_new
        CHECK (new_status IN ('OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED')),
    CONSTRAINT ck_ticket_history_changed CHECK (old_status IS DISTINCT FROM new_status)
);


-- ---------------------------------------------------------------------
-- 17. fault_records : arıza kaydı. ticket_id dolu = talebe bağlı, NULL = bağımsız.
-- Bağlıysa talep aynı cihaza ait olmak zorundadır (bileşik FK).
-- ---------------------------------------------------------------------
CREATE TABLE fault_records (
    fault_id        INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_id        INTEGER      NOT NULL,
    ticket_id       INTEGER,
    reported_by_id  INTEGER      NOT NULL,
    fault_type      VARCHAR(20)  NOT NULL DEFAULT 'HARDWARE',
    severity        VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM',
    description     TEXT         NOT NULL,
    cause           VARCHAR(500),                -- arızanın nedeni (tespit edilince)
    action_taken    VARCHAR(500),                -- yapılan işlem
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    reported_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resolved_at     TIMESTAMPTZ,
    resolution_note VARCHAR(1000),               -- sonuç
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_fault_records PRIMARY KEY (fault_id),
    -- bakım kayıtlarındaki bileşik FK'nin hedefi
    CONSTRAINT uq_faults_id_asset UNIQUE (fault_id, asset_id),
    CONSTRAINT fk_faults_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_faults_ticket
        FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets (ticket_id, asset_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_faults_reported_by
        FOREIGN KEY (reported_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_faults_description_not_blank CHECK (description ~ '[^[:space:]]'),
    CONSTRAINT ck_faults_type CHECK (fault_type IN ('HARDWARE', 'SOFTWARE', 'NETWORK', 'OTHER')),
    CONSTRAINT ck_faults_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_faults_status CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'UNRESOLVED')),
    CONSTRAINT ck_faults_resolved_order CHECK (resolved_at IS NULL OR resolved_at >= reported_at),
    -- RESOLVED / UNRESOLVED (kapanmış) <=> resolved_at dolu ve çözüm notu dolu
    CONSTRAINT ck_faults_resolved_consistency
        CHECK ((status IN ('RESOLVED', 'UNRESOLVED')) = (resolved_at IS NOT NULL)),
    CONSTRAINT ck_faults_resolution_note
        CHECK (status NOT IN ('RESOLVED', 'UNRESOLVED')
               OR (resolution_note IS NOT NULL AND resolution_note ~ '[^[:space:]]'))
);


-- ---------------------------------------------------------------------
-- 18. maintenance_records : planlı bakım / arıza onarımı
-- Tür: PREVENTIVE (önleyici, periyodik) | CORRECTIVE (düzeltici, onarım). v3'teki
-- REPAIR/UPGRADE -> CORRECTIVE'e birleştirildi (bkz. docs).
-- Açık bakım = IN_PROGRESS veya WAITING (cihaz başına en fazla 1; 02_indexes.sql).
-- ---------------------------------------------------------------------
CREATE TABLE maintenance_records (
    maintenance_id   INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_id         INTEGER      NOT NULL,
    ticket_id        INTEGER,
    fault_id         INTEGER,
    maintenance_type VARCHAR(20)  NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PLANNED',
    scheduled_date   DATE         NOT NULL,
    started_date     DATE,
    completed_date   DATE,
    assigned_to_id   INTEGER,                -- işi yapan IT personeli (IT_STAFF olmalı: trigger)
    cost             NUMERIC(12,2),
    covered_by_warranty BOOLEAN   NOT NULL DEFAULT false,   -- true: maliyet garantiye aittir
    service_provider VARCHAR(150),
    description      TEXT,                  -- yapılan işlem
    parts_replaced   VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by_id    INTEGER      NOT NULL,

    CONSTRAINT pk_maintenance_records PRIMARY KEY (maintenance_id),
    CONSTRAINT fk_maintenance_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_maintenance_ticket
        FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets (ticket_id, asset_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_maintenance_fault
        FOREIGN KEY (fault_id, asset_id) REFERENCES fault_records (fault_id, asset_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_maintenance_assignee
        FOREIGN KEY (assigned_to_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_maintenance_updated_by
        FOREIGN KEY (updated_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_maintenance_type CHECK (maintenance_type IN ('PREVENTIVE', 'CORRECTIVE')),
    CONSTRAINT ck_maintenance_status
        CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'WAITING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_maintenance_cost CHECK (cost IS NULL OR cost >= 0),
    -- Açık bakımda fiili başlangıç zorunlu, PLANNED'da boş (COMPLETED/CANCELLED serbest)
    CONSTRAINT ck_maintenance_started
        CHECK ((status IN ('IN_PROGRESS', 'WAITING') AND started_date IS NOT NULL)
            OR (status = 'PLANNED' AND started_date IS NULL)
            OR  status IN ('COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_maintenance_dates
        CHECK (started_date IS NULL OR completed_date IS NULL OR completed_date >= started_date),
    CONSTRAINT ck_maintenance_completed CHECK ((status = 'COMPLETED') = (completed_date IS NOT NULL))
);


-- ---------------------------------------------------------------------
-- 19. maintenance_status_history : bakım durum geçmişi (yalnızca eklenir; trigger yazar)
-- ---------------------------------------------------------------------
CREATE TABLE maintenance_status_history (
    history_id     BIGINT GENERATED ALWAYS AS IDENTITY,
    maintenance_id INTEGER     NOT NULL,
    old_status     VARCHAR(20),
    new_status     VARCHAR(20) NOT NULL,
    changed_by_id  INTEGER     NOT NULL,
    changed_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_maintenance_status_history PRIMARY KEY (history_id),
    CONSTRAINT fk_maint_history_maintenance
        FOREIGN KEY (maintenance_id) REFERENCES maintenance_records (maintenance_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_maint_history_changed_by
        FOREIGN KEY (changed_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_maint_history_old
        CHECK (old_status IN ('PLANNED', 'IN_PROGRESS', 'WAITING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_maint_history_new
        CHECK (new_status IN ('PLANNED', 'IN_PROGRESS', 'WAITING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_maint_history_changed CHECK (old_status IS DISTINCT FROM new_status)
);


-- ---------------------------------------------------------------------
-- 20. warranty_service_records : garanti kapsamında üretici/servise gönderim geçmişi
-- Bakım kaydından ayrıdır (maliyet garantiye ait, servis sağlayıcı tedarikçidir).
-- ---------------------------------------------------------------------
CREATE TABLE warranty_service_records (
    warranty_service_id INTEGER GENERATED ALWAYS AS IDENTITY,
    asset_id            INTEGER      NOT NULL,
    ticket_id           INTEGER,
    supplier_id         INTEGER,               -- servisi yapan tedarikçi / yetkili servis
    sent_date           DATE         NOT NULL,
    returned_date       DATE,
    status              VARCHAR(20)  NOT NULL DEFAULT 'SENT',
    covered_by_warranty BOOLEAN      NOT NULL DEFAULT true,
    cost                NUMERIC(12,2),
    issue_description   TEXT         NOT NULL,
    result_note         VARCHAR(1000),
    created_by_id       INTEGER      NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_warranty_service_records PRIMARY KEY (warranty_service_id),
    CONSTRAINT fk_wsr_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_wsr_ticket
        FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets (ticket_id, asset_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_wsr_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers (supplier_id) ON DELETE RESTRICT,
    CONSTRAINT fk_wsr_created_by
        FOREIGN KEY (created_by_id) REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_wsr_status CHECK (status IN ('SENT', 'COMPLETED', 'REJECTED')),
    CONSTRAINT ck_wsr_dates CHECK (returned_date IS NULL OR returned_date >= sent_date),
    CONSTRAINT ck_wsr_cost CHECK (cost IS NULL OR cost >= 0),
    CONSTRAINT ck_wsr_description_not_blank CHECK (issue_description ~ '[^[:space:]]'),
    -- SENT <=> returned_date boş; sonuçlanmış servis kaydı geri dönüş tarihi taşır
    CONSTRAINT ck_wsr_returned_consistency CHECK ((status = 'SENT') = (returned_date IS NULL))
);


-- ---------------------------------------------------------------------
-- 21. notifications : uygulama içi bildirim (e-posta / gerçek zamanlı bildirim YOK).
-- recipient_id: alıcı kullanıcı. dedup_key: aynı bildirimin tekrar üretilmesini engeller
-- (UNIQUE(recipient_id, dedup_key); NULL dedup_key sınırsızdır).
-- ---------------------------------------------------------------------
CREATE TABLE notifications (
    notification_id   BIGINT GENERATED ALWAYS AS IDENTITY,
    recipient_id      INTEGER      NOT NULL,
    notification_type VARCHAR(30)  NOT NULL,
    severity          VARCHAR(10)  NOT NULL DEFAULT 'INFO',
    title             VARCHAR(200) NOT NULL,
    message           VARCHAR(1000),
    asset_id          INTEGER,
    ticket_id         INTEGER,
    maintenance_id    INTEGER,
    dedup_key         VARCHAR(150),
    is_read           BOOLEAN      NOT NULL DEFAULT false,
    read_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_notifications PRIMARY KEY (notification_id),
    CONSTRAINT uq_notifications_dedup UNIQUE (recipient_id, dedup_key),
    CONSTRAINT fk_notifications_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_asset
        FOREIGN KEY (asset_id) REFERENCES assets (asset_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (ticket_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_maintenance
        FOREIGN KEY (maintenance_id) REFERENCES maintenance_records (maintenance_id)
        ON DELETE RESTRICT,
    CONSTRAINT ck_notifications_type
        CHECK (notification_type IN ('WARRANTY_EXPIRING', 'MAINTENANCE_UPCOMING', 'MAINTENANCE_OVERDUE',
                                     'TICKET_ASSIGNED', 'TICKET_STATUS_CHANGED', 'ASSET_ASSIGNED', 'GENERAL')),
    CONSTRAINT ck_notifications_severity CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    CONSTRAINT ck_notifications_title_not_blank CHECK (title ~ '[^[:space:]]'),
    CONSTRAINT ck_notifications_read CHECK (is_read = (read_at IS NOT NULL))
);


-- ---------------------------------------------------------------------
-- 22. audit_logs : işlem geçmişi. Yalnızca eklenir; UPDATE/DELETE/TRUNCATE trigger ile
-- herkese (tablo sahibi dahil) kapalıdır. Kayıtları backend yazar (kim yaptığını bilen katman).
-- actor_user_id NULL = sistem işlemi (örn. zamanlanmış görev).
-- ---------------------------------------------------------------------
CREATE TABLE audit_logs (
    audit_id      BIGINT GENERATED ALWAYS AS IDENTITY,
    actor_user_id INTEGER,
    action        VARCHAR(30) NOT NULL,
    entity_type   VARCHAR(50) NOT NULL,
    entity_id     BIGINT,
    old_values    JSONB,
    new_values    JSONB,
    ip_address    INET,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_audit_logs PRIMARY KEY (audit_id),
    CONSTRAINT fk_audit_actor
        FOREIGN KEY (actor_user_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT ck_audit_action
        CHECK (action IN ('CREATE', 'UPDATE', 'DEACTIVATE', 'STATUS_CHANGE', 'ASSIGN', 'RETURN',
                          'LOGIN_SUCCESS', 'LOGIN_FAILED', 'PASSWORD_RESET', 'ROLE_CHANGE')),
    CONSTRAINT ck_audit_entity_not_blank CHECK (entity_type ~ '[^[:space:]]')
);


-- ---------------------------------------------------------------------
-- Açıklamalar (pgAdmin'de görünür)
-- ---------------------------------------------------------------------
COMMENT ON TABLE departments               IS 'Departman listesi';
COMMENT ON TABLE employees                 IS 'Tüm çalışanlar; ayrılanlar silinmez is_active=false yapılır';
COMMENT ON TABLE users                     IS 'Giriş hesabı ve rol (ADMIN/IT_STAFF/EMPLOYEE); giriş adı = employees.email';
COMMENT ON TABLE suppliers                 IS 'Tedarikçiler';
COMMENT ON TABLE purchases                 IS 'Satın alma (fatura) başlığı; bir satın alma birden fazla cihaz içerebilir';
COMMENT ON TABLE asset_categories          IS 'Cihaz türleri, teknik özellik tablosu türü ve periyodik bakım aralığı';
COMMENT ON TABLE assets                    IS 'Fiziksel IT cihazları (envanter kartı), durum saklanır';
COMMENT ON TABLE computer_specs            IS 'Bilgisayar teknik özellikleri (assets ile 1:0..1)';
COMMENT ON TABLE printer_specs             IS 'Yazıcı teknik özellikleri (assets ile 1:0..1)';
COMMENT ON TABLE network_device_specs      IS 'Ağ cihazı teknik özellikleri (assets ile 1:0..1)';
COMMENT ON TABLE monitor_specs             IS 'Monitör teknik özellikleri (assets ile 1:0..1)';
COMMENT ON TABLE asset_location_history    IS 'Cihaz konum geçmişi; güncel konum valid_to IS NULL';
COMMENT ON TABLE assignments               IS 'Zimmet ve iade geçmişi; returned_at IS NULL = aktif zimmet';
COMMENT ON TABLE support_tickets           IS 'Destek talepleri (mevcut durum)';
COMMENT ON TABLE ticket_comments           IS 'Destek talebi yorumları';
COMMENT ON TABLE ticket_status_history     IS 'Destek talebi durum geçmişi (append-only, trigger yazar)';
COMMENT ON TABLE fault_records             IS 'Arıza kayıtları; talebe bağlı veya bağımsız';
COMMENT ON TABLE maintenance_records       IS 'Bakım ve onarım kayıtları';
COMMENT ON TABLE maintenance_status_history IS 'Bakım durum geçmişi (append-only, trigger yazar)';
COMMENT ON TABLE warranty_service_records  IS 'Garanti kapsamındaki servis geçmişi';
COMMENT ON TABLE notifications             IS 'Uygulama içi bildirimler (e-posta/gerçek zamanlı yok)';
COMMENT ON TABLE audit_logs                IS 'İşlem geçmişi (append-only; değiştirilemez)';

COMMENT ON COLUMN assets.status IS 'AVAILABLE/ASSIGNED/IN_MAINTENANCE/FAULTY/RETIRED; tutarlılık trigger ile korunur';
COMMENT ON COLUMN assets.department_id IS 'NULL: kişisel/depoda. Dolu: ortak kullanım (aktif zimmeti OLMAMALI)';
COMMENT ON COLUMN assets.spec_type IS 'asset_categories.spec_type kopyası (bileşik FK ile tutarlı)';
COMMENT ON COLUMN assignments.returned_at IS 'NULL = zimmet hâlâ aktif';
COMMENT ON COLUMN support_tickets.updated_by_id IS 'Son değişikliği yapan; durum geçmişi satırı bundan yazılır';
COMMENT ON COLUMN maintenance_records.status IS 'Açık bakım = IN_PROGRESS veya WAITING (cihaz başına en fazla 1)';
COMMENT ON COLUMN notifications.dedup_key IS 'Aynı bildirimi iki kez üretmemek için alıcı başına tekil anahtar';
