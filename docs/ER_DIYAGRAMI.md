# ER Diyagramı (v4, 22 tablo)

Diyagram ve aşağıdaki tablo yapısı **canlı veritabanı kataloğundan otomatik üretilmiştir** (şema ile birebir uyumludur). Mermaid kodu `erDiagram`'dır; görüntüleyen araç Mermaid desteklemiyorsa `er_diyagrami.png` kullanın.

![ER diyagramı](er_diyagrami.png)

## Modüllere göre özet

| Modül | Tablolar | Önemli ilişkiler |
|---|---|---|
| Kurum | `departments` 1-N `employees` | çalışan bir departmana aittir |
| Kullanıcı | `employees` 1-0..1 `users` | rol `users.role`; onaylayan `users.approved_by_id` (kendi kendine FK) |
| Satın alma | `suppliers` 1-N `purchases` 1-N `assets` | bir satın alma birden çok cihaz |
| Envanter | `asset_categories` 1-N `assets`; `assets` 1-0..1 `*_specs` | bileşik FK `(category_id, spec_type)` ve `(asset_id, spec_type)` |
| Konum | `assets` 1-N `asset_location_history` | güncel konum `valid_to IS NULL` |
| Zimmet | `employees` N-M `assets` (ara tablo `assignments`) | tek aktif zimmet: partial unique index |
| Destek | `support_tickets` 1-N `ticket_comments`, `ticket_status_history` | asset isteğe bağlı |
| Arıza | `fault_records` N-0..1 `support_tickets` | bileşik FK `(ticket_id, asset_id)` |
| Bakım | `maintenance_records` N-0..1 `support_tickets`, `fault_records`; 1-N `maintenance_status_history` | aynı cihaz zorunlu (bileşik FK) |
| Garanti | `warranty_service_records` N-1 `assets`, N-0..1 `suppliers`/`support_tickets` | |
| Bildirim/Denetim | `notifications` N-1 `users`; `audit_logs` N-0..1 `users` | |

Kardinalite notasyonu: `||` tam bir, `|o` sıfır veya bir (FK sütunu NULL olabilir), `o{` sıfır veya çok.

## Mermaid kodu

```mermaid
erDiagram
    asset_categories {
        int category_id PK
        varchar name UK
        varchar spec_type UK
        int maintenance_interval_days
    }
    asset_location_history {
        int location_id PK
        int asset_id FK
        varchar building
        varchar floor
        varchar room
        timestamptz valid_from
        timestamptz valid_to
        int changed_by_id FK
        varchar note
    }
    assets {
        int asset_id PK
        varchar asset_tag UK
        int category_id FK
        varchar spec_type FK,UK
        int department_id FK
        int purchase_id FK
        varchar brand
        varchar model
        varchar serial_number UK
        numeric purchase_price
        date warranty_start_date
        date warranty_end_date
        varchar physical_condition
        varchar status
        text notes
        timestamptz created_at
        timestamptz updated_at
    }
    assignments {
        int assignment_id PK
        int asset_id FK
        int employee_id FK
        int assigned_by_id FK
        timestamptz assigned_at
        varchar delivery_condition
        timestamptz acknowledged_at
        timestamptz returned_at
        int returned_by_id FK
        varchar return_type
        varchar return_condition
        varchar damage_description
        varchar notes
    }
    audit_logs {
        bigint audit_id PK
        int actor_user_id FK
        varchar action
        varchar entity_type
        bigint entity_id
        jsonb old_values
        jsonb new_values
        inet ip_address
        timestamptz created_at
    }
    computer_specs {
        int asset_id PK,FK
        varchar spec_type FK
        varchar computer_kind
        varchar cpu
        int ram_gb
        int storage_gb
        varchar storage_type
        varchar os_name
        varchar os_version
    }
    departments {
        int department_id PK
        varchar name UK
        varchar description
        bool is_active
        timestamptz created_at
    }
    employees {
        int employee_id PK
        int department_id FK
        varchar first_name
        varchar last_name
        varchar email UK
        varchar phone
        varchar job_title
        date hire_date
        bool is_active
        timestamptz created_at
        timestamptz updated_at
    }
    fault_records {
        int fault_id PK
        int asset_id FK,UK
        int ticket_id FK
        int reported_by_id FK
        varchar fault_type
        varchar severity
        text description
        varchar cause
        varchar action_taken
        varchar status
        timestamptz reported_at
        timestamptz resolved_at
        varchar resolution_note
        timestamptz updated_at
    }
    maintenance_records {
        int maintenance_id PK
        int asset_id FK
        int ticket_id FK
        int fault_id FK
        varchar maintenance_type
        varchar status
        date scheduled_date
        date started_date
        date completed_date
        int assigned_to_id FK
        numeric cost
        bool covered_by_warranty
        varchar service_provider
        text description
        varchar parts_replaced
        timestamptz created_at
        timestamptz updated_at
        int updated_by_id FK
    }
    maintenance_status_history {
        bigint history_id PK
        int maintenance_id FK
        varchar old_status
        varchar new_status
        int changed_by_id FK
        timestamptz changed_at
    }
    monitor_specs {
        int asset_id PK,FK
        varchar spec_type FK
        numeric screen_size_inch
        varchar resolution
        varchar panel_type
    }
    network_device_specs {
        int asset_id PK,FK
        varchar spec_type FK
        varchar device_type
        int port_count
        inet ip_address
        macaddr mac_address
        varchar firmware_version
    }
    notifications {
        bigint notification_id PK
        int recipient_id FK,UK
        varchar notification_type
        varchar severity
        varchar title
        varchar message
        int asset_id FK
        int ticket_id FK
        int maintenance_id FK
        varchar dedup_key UK
        bool is_read
        timestamptz read_at
        timestamptz created_at
    }
    printer_specs {
        int asset_id PK,FK
        varchar spec_type FK
        varchar printer_type
        bool is_color
        bool is_duplex
        inet ip_address
    }
    purchases {
        int purchase_id PK
        int supplier_id FK,UK
        varchar invoice_number UK
        date purchase_date
        varchar notes
        int created_by_id FK
        timestamptz created_at
    }
    suppliers {
        int supplier_id PK
        varchar name UK
        varchar contact_name
        varchar phone
        varchar email
        varchar address
        bool is_active
        timestamptz created_at
    }
    support_tickets {
        int ticket_id PK
        int requester_id FK
        int asset_id FK,UK
        int assigned_to_id FK
        varchar ticket_type
        varchar category
        varchar title
        text description
        varchar priority
        varchar status
        varchar resolution_note
        timestamptz created_at
        timestamptz resolved_at
        timestamptz updated_at
        int updated_by_id FK
    }
    ticket_comments {
        bigint comment_id PK
        int ticket_id FK
        int author_id FK
        varchar body
        timestamptz created_at
    }
    ticket_status_history {
        bigint history_id PK
        int ticket_id FK
        varchar old_status
        varchar new_status
        int changed_by_id FK
        timestamptz changed_at
    }
    users {
        int user_id PK
        int employee_id FK,UK
        varchar password_hash
        varchar role
        varchar account_status
        bool must_change_password
        int failed_login_attempts
        timestamptz locked_until
        timestamptz last_login_at
        timestamptz password_reset_requested_at
        int approved_by_id FK
        timestamptz approved_at
        timestamptz created_at
        timestamptz updated_at
    }
    warranty_service_records {
        int warranty_service_id PK
        int asset_id FK
        int ticket_id FK
        int supplier_id FK
        date sent_date
        date returned_date
        varchar status
        bool covered_by_warranty
        numeric cost
        text issue_description
        varchar result_note
        int created_by_id FK
        timestamptz created_at
    }
    assets ||--o{ asset_location_history : "asset_id"
    employees ||--o{ asset_location_history : "changed_by_id"
    asset_categories ||--o{ assets : "category_id,spec_type"
    departments |o--o{ assets : "department_id"
    purchases |o--o{ assets : "purchase_id"
    assets ||--o{ assignments : "asset_id"
    employees ||--o{ assignments : "assigned_by_id"
    employees ||--o{ assignments : "employee_id"
    employees |o--o{ assignments : "returned_by_id"
    users |o--o{ audit_logs : "actor_user_id"
    assets ||--o{ computer_specs : "asset_id,spec_type"
    departments ||--o{ employees : "department_id"
    assets ||--o{ fault_records : "asset_id"
    employees ||--o{ fault_records : "reported_by_id"
    support_tickets |o--o{ fault_records : "asset_id,ticket_id"
    assets ||--o{ maintenance_records : "asset_id"
    employees |o--o{ maintenance_records : "assigned_to_id"
    fault_records |o--o{ maintenance_records : "asset_id,fault_id"
    support_tickets |o--o{ maintenance_records : "asset_id,ticket_id"
    employees ||--o{ maintenance_records : "updated_by_id"
    employees ||--o{ maintenance_status_history : "changed_by_id"
    maintenance_records ||--o{ maintenance_status_history : "maintenance_id"
    assets ||--o{ monitor_specs : "asset_id,spec_type"
    assets ||--o{ network_device_specs : "asset_id,spec_type"
    assets |o--o{ notifications : "asset_id"
    maintenance_records |o--o{ notifications : "maintenance_id"
    users ||--o{ notifications : "recipient_id"
    support_tickets |o--o{ notifications : "ticket_id"
    assets ||--o{ printer_specs : "asset_id,spec_type"
    employees ||--o{ purchases : "created_by_id"
    suppliers ||--o{ purchases : "supplier_id"
    assets |o--o{ support_tickets : "asset_id"
    employees |o--o{ support_tickets : "assigned_to_id"
    employees ||--o{ support_tickets : "requester_id"
    employees ||--o{ support_tickets : "updated_by_id"
    employees ||--o{ ticket_comments : "author_id"
    support_tickets ||--o{ ticket_comments : "ticket_id"
    employees ||--o{ ticket_status_history : "changed_by_id"
    support_tickets ||--o{ ticket_status_history : "ticket_id"
    users |o--o{ users : "approved_by_id"
    employees ||--o| users : "employee_id"
    assets ||--o{ warranty_service_records : "asset_id"
    employees ||--o{ warranty_service_records : "created_by_id"
    suppliers |o--o{ warranty_service_records : "supplier_id"
    support_tickets |o--o{ warranty_service_records : "asset_id,ticket_id"
```
