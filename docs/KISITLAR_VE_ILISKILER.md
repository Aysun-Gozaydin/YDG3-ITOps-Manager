# Kısıtlar, İlişkiler ve Indexler (v4)

Bu belgedeki kısıt tanımları **canlı veritabanı kataloğundan** (`pg_get_constraintdef`) otomatik üretilmiştir; şema ile birebir uyumludur. **Toplam 162 kısıt:** 22 PRIMARY KEY, 45 FOREIGN KEY, 13 UNIQUE, 82 CHECK. Tüm FK'ler `ON DELETE RESTRICT`'tır.

## Veritabanı seviyesinde korunan tablolar arası kurallar

CHECK yalnızca tek satıra bakar; aşağıdaki kurallar trigger / index ile korunur (`05_triggers.sql`, `02_indexes.sql`).

| Kural | Mekanizma |
|---|---|
| Aynı cihaz aynı anda tek kişide | `uq_assignments_active_asset` (partial unique, `returned_at IS NULL`) |
| Cihazda aynı anda tek açık bakım | `uq_maintenance_open_asset` (`IN_PROGRESS`, `WAITING`) |
| Cihazın tek güncel konumu | `uq_location_current_asset` (`valid_to IS NULL`) |
| Zimmet yalnızca `AVAILABLE`, ortak olmayan cihaza, aktif çalışana | `trg_assignments_01_before_insert` (satır kilidi `FOR UPDATE`) |
| Cihaz durum değişmezleri I1-I5 | `ctrg_assets/assignments/maintenance_consistency` (deferred) |
| Zimmet -> `ASSIGNED`, iade -> `AVAILABLE` | `trg_assignments_02_after_insert`, `trg_assignments_04_after_return` |
| Bakım açılır/kapanır -> cihaz durumu | `trg_maintenance_03_sync_asset` |
| Bakım durum geçişleri, kapanan kayıt değişmez | `trg_maintenance_02_guard` |
| Talep durum geçişleri, `CLOSED` sonlu, açılış `OPEN` | `trg_tickets_02_guard` |
| Atanan = aktif `IT_STAFF` | `fn_assert_it_staff` (talep ve bakımda) |
| Talep/bakım durum geçmişi otomatik | `trg_tickets_03_history`, `trg_maintenance_04_history` |
| Geçmiş ve audit değiştirilemez | `fn_block_modification` (UPDATE/DELETE/TRUNCATE) |
| Ana kayıtlar silinemez | `fn_block_delete` (9 tablo) |
| Çalışan pasife alma: zimmet varsa engel, hesap `DISABLED` | `trg_employees_02_deactivate` |
| Hesap onayı: başka aktif ADMIN | `trg_users_02_guard` |
| Garanti kapsamlı servis garanti süresinde | `trg_warranty_service_01_guard` |
| Konum: önceki otomatik kapanır, geçmiş değişmez | `trg_location_01/02` |
| `updated_at` otomatik | `fn_set_updated_at` (6 tablo) |

## Kısıtlar (tablo tablo)

### `asset_categories` (6 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_asset_categories` | PRIMARY KEY | `PRIMARY KEY (category_id)` |
| `uq_asset_categories_id_spec` | UNIQUE | `UNIQUE (category_id, spec_type)` |
| `uq_asset_categories_name` | UNIQUE | `UNIQUE (name)` |
| `ck_asset_categories_interval` | CHECK | `CHECK (((maintenance_interval_days IS NULL) OR (maintenance_interval_days > 0)))` |
| `ck_asset_categories_not_blank` | CHECK | `CHECK (((name)::text ~ '[^[:space:]]'::text))` |
| `ck_asset_categories_spec_type` | CHECK | `CHECK (((spec_type)::text = ANY ((ARRAY['COMPUTER'::character varying, 'PRINTER'::character varying, 'NETWORK'::character varying, 'MONITOR'::character varying, 'NONE'::character varying])::text[])))` |

### `asset_location_history` (5 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_asset_location_history` | PRIMARY KEY | `PRIMARY KEY (location_id)` |
| `fk_location_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_location_changed_by` | FOREIGN KEY | `FOREIGN KEY (changed_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `ck_location_not_blank` | CHECK | `CHECK (((building)::text ~ '[^[:space:]]'::text))` |
| `ck_location_period` | CHECK | `CHECK (((valid_to IS NULL) OR (valid_to >= valid_from)))` |

### `assets` (13 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_assets` | PRIMARY KEY | `PRIMARY KEY (asset_id)` |
| `fk_assets_category` | FOREIGN KEY | `FOREIGN KEY (category_id, spec_type) REFERENCES asset_categories(category_id, spec_type) ON DELETE RESTRICT` |
| `fk_assets_department` | FOREIGN KEY | `FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE RESTRICT` |
| `fk_assets_purchase` | FOREIGN KEY | `FOREIGN KEY (purchase_id) REFERENCES purchases(purchase_id) ON DELETE RESTRICT` |
| `uq_assets_asset_tag` | UNIQUE | `UNIQUE (asset_tag)` |
| `uq_assets_id_spec` | UNIQUE | `UNIQUE (asset_id, spec_type)` |
| `uq_assets_serial` | UNIQUE | `UNIQUE (serial_number)` |
| `ck_assets_condition` | CHECK | `CHECK (((physical_condition)::text = ANY ((ARRAY['NEW'::character varying, 'GOOD'::character varying, 'FAIR'::character varying, 'POOR'::character varying, 'DAMAGED'::character varying])::text[])))` |
| `ck_assets_not_blank` | CHECK | `CHECK ((((asset_tag)::text ~ '[^[:space:]]'::text) AND ((brand)::text ~ '[^[:space:]]'::text) AND ((model)::text ~ '[^[:space:]]'::text) AND ((serial_number IS NULL) OR ((serial_number)::text ~ '[^[:space:]]'::text))))` |
| `ck_assets_price` | CHECK | `CHECK (((purchase_price IS NULL) OR (purchase_price >= (0)::numeric)))` |
| `ck_assets_status` | CHECK | `CHECK (((status)::text = ANY ((ARRAY['AVAILABLE'::character varying, 'ASSIGNED'::character varying, 'IN_MAINTENANCE'::character varying, 'FAULTY'::character varying, 'RETIRED'::character varying])::text[])))` |
| `ck_assets_warranty_order` | CHECK | `CHECK (((warranty_end_date IS NULL) OR (warranty_end_date >= warranty_start_date)))` |
| `ck_assets_warranty_pair` | CHECK | `CHECK (((warranty_start_date IS NULL) = (warranty_end_date IS NULL)))` |

### `assignments` (12 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_assignments` | PRIMARY KEY | `PRIMARY KEY (assignment_id)` |
| `fk_assignments_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_assignments_assigned_by` | FOREIGN KEY | `FOREIGN KEY (assigned_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_assignments_employee` | FOREIGN KEY | `FOREIGN KEY (employee_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_assignments_returned_by` | FOREIGN KEY | `FOREIGN KEY (returned_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `ck_assignments_ack` | CHECK | `CHECK (((acknowledged_at IS NULL) OR (acknowledged_at >= assigned_at)))` |
| `ck_assignments_damage_required` | CHECK | `CHECK ((((return_condition)::text IS DISTINCT FROM 'DAMAGED'::text) OR ((damage_description IS NOT NULL) AND ((damage_description)::text ~ '[^[:space:]]'::text))))` |
| `ck_assignments_dates` | CHECK | `CHECK (((returned_at IS NULL) OR (returned_at >= assigned_at)))` |
| `ck_assignments_delivery_condition` | CHECK | `CHECK (((delivery_condition)::text = ANY ((ARRAY['NEW'::character varying, 'GOOD'::character varying, 'FAIR'::character varying, 'POOR'::character varying, 'DAMAGED'::character varying])::text[])))` |
| `ck_assignments_return_all_or_none` | CHECK | `CHECK ((((returned_at IS NULL) AND (returned_by_id IS NULL) AND (return_type IS NULL) AND (return_condition IS NULL) AND (damage_description IS NULL)) OR ((returned_at IS NOT NULL) AND (returned_by_id IS NOT NULL) AND (return_type IS NOT NULL) AND (return_condition IS NOT NULL))))` |
| `ck_assignments_return_condition` | CHECK | `CHECK (((return_condition IS NULL) OR ((return_condition)::text = ANY ((ARRAY['NEW'::character varying, 'GOOD'::character varying, 'FAIR'::character varying, 'POOR'::character varying, 'DAMAGED'::character varying])::text[]))))` |
| `ck_assignments_return_type` | CHECK | `CHECK (((return_type IS NULL) OR ((return_type)::text = ANY ((ARRAY['RETURN'::character varying, 'TRANSFER'::character varying])::text[]))))` |

### `audit_logs` (4 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_audit_logs` | PRIMARY KEY | `PRIMARY KEY (audit_id)` |
| `fk_audit_actor` | FOREIGN KEY | `FOREIGN KEY (actor_user_id) REFERENCES users(user_id) ON DELETE RESTRICT` |
| `ck_audit_action` | CHECK | `CHECK (((action)::text = ANY ((ARRAY['CREATE'::character varying, 'UPDATE'::character varying, 'DEACTIVATE'::character varying, 'STATUS_CHANGE'::character varying, 'ASSIGN'::character varying, 'RETURN'::character varying, 'LOGIN_SUCCESS'::character varying, 'LOGIN_FAILED'::character varying, 'PASSWORD_RESET'::character varying, 'ROLE_CHANGE'::character varying])::text[])))` |
| `ck_audit_entity_not_blank` | CHECK | `CHECK (((entity_type)::text ~ '[^[:space:]]'::text))` |

### `computer_specs` (7 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_computer_specs` | PRIMARY KEY | `PRIMARY KEY (asset_id)` |
| `fk_computer_specs_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id, spec_type) REFERENCES assets(asset_id, spec_type) ON DELETE RESTRICT` |
| `ck_computer_specs_kind` | CHECK | `CHECK (((computer_kind)::text = ANY ((ARRAY['LAPTOP'::character varying, 'DESKTOP'::character varying, 'SERVER'::character varying])::text[])))` |
| `ck_computer_specs_ram` | CHECK | `CHECK (((ram_gb IS NULL) OR (ram_gb > 0)))` |
| `ck_computer_specs_storage` | CHECK | `CHECK (((storage_gb IS NULL) OR (storage_gb > 0)))` |
| `ck_computer_specs_storage_type` | CHECK | `CHECK (((storage_type IS NULL) OR ((storage_type)::text = ANY ((ARRAY['HDD'::character varying, 'SSD'::character varying, 'NVME'::character varying])::text[]))))` |
| `ck_computer_specs_type` | CHECK | `CHECK (((spec_type)::text = 'COMPUTER'::text))` |

### `departments` (3 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_departments` | PRIMARY KEY | `PRIMARY KEY (department_id)` |
| `uq_departments_name` | UNIQUE | `UNIQUE (name)` |
| `ck_departments_not_blank` | CHECK | `CHECK (((name)::text ~ '[^[:space:]]'::text))` |

### `employees` (5 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_employees` | PRIMARY KEY | `PRIMARY KEY (employee_id)` |
| `fk_employees_department` | FOREIGN KEY | `FOREIGN KEY (department_id) REFERENCES departments(department_id) ON DELETE RESTRICT` |
| `uq_employees_email` | UNIQUE | `UNIQUE (email)` |
| `ck_employees_email_lowercase` | CHECK | `CHECK (((email)::text = lower((email)::text)))` |
| `ck_employees_not_blank` | CHECK | `CHECK ((((first_name)::text ~ '[^[:space:]]'::text) AND ((last_name)::text ~ '[^[:space:]]'::text) AND ((email)::text ~ '[^[:space:]]'::text)))` |

### `fault_records` (12 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_fault_records` | PRIMARY KEY | `PRIMARY KEY (fault_id)` |
| `fk_faults_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_faults_reported_by` | FOREIGN KEY | `FOREIGN KEY (reported_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_faults_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets(ticket_id, asset_id) ON DELETE RESTRICT` |
| `uq_faults_id_asset` | UNIQUE | `UNIQUE (fault_id, asset_id)` |
| `ck_faults_description_not_blank` | CHECK | `CHECK ((description ~ '[^[:space:]]'::text))` |
| `ck_faults_resolution_note` | CHECK | `CHECK ((((status)::text <> ALL ((ARRAY['RESOLVED'::character varying, 'UNRESOLVED'::character varying])::text[])) OR ((resolution_note IS NOT NULL) AND ((resolution_note)::text ~ '[^[:space:]]'::text))))` |
| `ck_faults_resolved_consistency` | CHECK | `CHECK ((((status)::text = ANY ((ARRAY['RESOLVED'::character varying, 'UNRESOLVED'::character varying])::text[])) = (resolved_at IS NOT NULL)))` |
| `ck_faults_resolved_order` | CHECK | `CHECK (((resolved_at IS NULL) OR (resolved_at >= reported_at)))` |
| `ck_faults_severity` | CHECK | `CHECK (((severity)::text = ANY ((ARRAY['LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying, 'CRITICAL'::character varying])::text[])))` |
| `ck_faults_status` | CHECK | `CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'INVESTIGATING'::character varying, 'RESOLVED'::character varying, 'UNRESOLVED'::character varying])::text[])))` |
| `ck_faults_type` | CHECK | `CHECK (((fault_type)::text = ANY ((ARRAY['HARDWARE'::character varying, 'SOFTWARE'::character varying, 'NETWORK'::character varying, 'OTHER'::character varying])::text[])))` |

### `maintenance_records` (12 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_maintenance_records` | PRIMARY KEY | `PRIMARY KEY (maintenance_id)` |
| `fk_maintenance_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_maintenance_assignee` | FOREIGN KEY | `FOREIGN KEY (assigned_to_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_maintenance_fault` | FOREIGN KEY | `FOREIGN KEY (fault_id, asset_id) REFERENCES fault_records(fault_id, asset_id) ON DELETE RESTRICT` |
| `fk_maintenance_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets(ticket_id, asset_id) ON DELETE RESTRICT` |
| `fk_maintenance_updated_by` | FOREIGN KEY | `FOREIGN KEY (updated_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `ck_maintenance_completed` | CHECK | `CHECK ((((status)::text = 'COMPLETED'::text) = (completed_date IS NOT NULL)))` |
| `ck_maintenance_cost` | CHECK | `CHECK (((cost IS NULL) OR (cost >= (0)::numeric)))` |
| `ck_maintenance_dates` | CHECK | `CHECK (((started_date IS NULL) OR (completed_date IS NULL) OR (completed_date >= started_date)))` |
| `ck_maintenance_started` | CHECK | `CHECK (((((status)::text = ANY ((ARRAY['IN_PROGRESS'::character varying, 'WAITING'::character varying])::text[])) AND (started_date IS NOT NULL)) OR (((status)::text = 'PLANNED'::text) AND (started_date IS NULL)) OR ((status)::text = ANY ((ARRAY['COMPLETED'::character varying, 'CANCELLED'::character varying])::text[]))))` |
| `ck_maintenance_status` | CHECK | `CHECK (((status)::text = ANY ((ARRAY['PLANNED'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[])))` |
| `ck_maintenance_type` | CHECK | `CHECK (((maintenance_type)::text = ANY ((ARRAY['PREVENTIVE'::character varying, 'CORRECTIVE'::character varying])::text[])))` |

### `maintenance_status_history` (6 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_maintenance_status_history` | PRIMARY KEY | `PRIMARY KEY (history_id)` |
| `fk_maint_history_changed_by` | FOREIGN KEY | `FOREIGN KEY (changed_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_maint_history_maintenance` | FOREIGN KEY | `FOREIGN KEY (maintenance_id) REFERENCES maintenance_records(maintenance_id) ON DELETE RESTRICT` |
| `ck_maint_history_changed` | CHECK | `CHECK (((old_status)::text IS DISTINCT FROM (new_status)::text))` |
| `ck_maint_history_new` | CHECK | `CHECK (((new_status)::text = ANY ((ARRAY['PLANNED'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[])))` |
| `ck_maint_history_old` | CHECK | `CHECK (((old_status)::text = ANY ((ARRAY['PLANNED'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[])))` |

### `monitor_specs` (5 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_monitor_specs` | PRIMARY KEY | `PRIMARY KEY (asset_id)` |
| `fk_monitor_specs_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id, spec_type) REFERENCES assets(asset_id, spec_type) ON DELETE RESTRICT` |
| `ck_monitor_specs_panel` | CHECK | `CHECK (((panel_type IS NULL) OR ((panel_type)::text = ANY ((ARRAY['IPS'::character varying, 'VA'::character varying, 'TN'::character varying, 'OLED'::character varying])::text[]))))` |
| `ck_monitor_specs_size` | CHECK | `CHECK ((screen_size_inch > (0)::numeric))` |
| `ck_monitor_specs_type` | CHECK | `CHECK (((spec_type)::text = 'MONITOR'::text))` |

### `network_device_specs` (5 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_network_device_specs` | PRIMARY KEY | `PRIMARY KEY (asset_id)` |
| `fk_network_device_specs_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id, spec_type) REFERENCES assets(asset_id, spec_type) ON DELETE RESTRICT` |
| `ck_network_device_specs_device_type` | CHECK | `CHECK (((device_type)::text = ANY ((ARRAY['SWITCH'::character varying, 'ROUTER'::character varying, 'ACCESS_POINT'::character varying, 'FIREWALL'::character varying])::text[])))` |
| `ck_network_device_specs_ports` | CHECK | `CHECK (((port_count IS NULL) OR (port_count > 0)))` |
| `ck_network_device_specs_type` | CHECK | `CHECK (((spec_type)::text = 'NETWORK'::text))` |

### `notifications` (10 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_notifications` | PRIMARY KEY | `PRIMARY KEY (notification_id)` |
| `fk_notifications_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_notifications_maintenance` | FOREIGN KEY | `FOREIGN KEY (maintenance_id) REFERENCES maintenance_records(maintenance_id) ON DELETE RESTRICT` |
| `fk_notifications_recipient` | FOREIGN KEY | `FOREIGN KEY (recipient_id) REFERENCES users(user_id) ON DELETE RESTRICT` |
| `fk_notifications_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id) REFERENCES support_tickets(ticket_id) ON DELETE RESTRICT` |
| `uq_notifications_dedup` | UNIQUE | `UNIQUE (recipient_id, dedup_key)` |
| `ck_notifications_read` | CHECK | `CHECK ((is_read = (read_at IS NOT NULL)))` |
| `ck_notifications_severity` | CHECK | `CHECK (((severity)::text = ANY ((ARRAY['INFO'::character varying, 'WARNING'::character varying, 'CRITICAL'::character varying])::text[])))` |
| `ck_notifications_title_not_blank` | CHECK | `CHECK (((title)::text ~ '[^[:space:]]'::text))` |
| `ck_notifications_type` | CHECK | `CHECK (((notification_type)::text = ANY ((ARRAY['WARRANTY_EXPIRING'::character varying, 'MAINTENANCE_UPCOMING'::character varying, 'MAINTENANCE_OVERDUE'::character varying, 'TICKET_ASSIGNED'::character varying, 'TICKET_STATUS_CHANGED'::character varying, 'ASSET_ASSIGNED'::character varying, 'GENERAL'::character varying])::text[])))` |

### `printer_specs` (4 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_printer_specs` | PRIMARY KEY | `PRIMARY KEY (asset_id)` |
| `fk_printer_specs_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id, spec_type) REFERENCES assets(asset_id, spec_type) ON DELETE RESTRICT` |
| `ck_printer_specs_printer_type` | CHECK | `CHECK (((printer_type)::text = ANY ((ARRAY['LASER'::character varying, 'INKJET'::character varying, 'DOT_MATRIX'::character varying, 'MULTIFUNCTION'::character varying])::text[])))` |
| `ck_printer_specs_type` | CHECK | `CHECK (((spec_type)::text = 'PRINTER'::text))` |

### `purchases` (5 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_purchases` | PRIMARY KEY | `PRIMARY KEY (purchase_id)` |
| `fk_purchases_created_by` | FOREIGN KEY | `FOREIGN KEY (created_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_purchases_supplier` | FOREIGN KEY | `FOREIGN KEY (supplier_id) REFERENCES suppliers(supplier_id) ON DELETE RESTRICT` |
| `uq_purchases_supplier_invoice` | UNIQUE | `UNIQUE (supplier_id, invoice_number)` |
| `ck_purchases_not_blank` | CHECK | `CHECK (((invoice_number)::text ~ '[^[:space:]]'::text))` |

### `suppliers` (4 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_suppliers` | PRIMARY KEY | `PRIMARY KEY (supplier_id)` |
| `uq_suppliers_name` | UNIQUE | `UNIQUE (name)` |
| `ck_suppliers_email_lowercase` | CHECK | `CHECK (((email IS NULL) OR ((email)::text = lower((email)::text))))` |
| `ck_suppliers_not_blank` | CHECK | `CHECK (((name)::text ~ '[^[:space:]]'::text))` |

### `support_tickets` (15 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_support_tickets` | PRIMARY KEY | `PRIMARY KEY (ticket_id)` |
| `fk_tickets_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_tickets_assignee` | FOREIGN KEY | `FOREIGN KEY (assigned_to_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_tickets_requester` | FOREIGN KEY | `FOREIGN KEY (requester_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_tickets_updated_by` | FOREIGN KEY | `FOREIGN KEY (updated_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `uq_tickets_id_asset` | UNIQUE | `UNIQUE (ticket_id, asset_id)` |
| `ck_tickets_assignee_required` | CHECK | `CHECK ((((status)::text <> ALL ((ARRAY['IN_PROGRESS'::character varying, 'WAITING'::character varying])::text[])) OR (assigned_to_id IS NOT NULL)))` |
| `ck_tickets_category` | CHECK | `CHECK (((category)::text = ANY ((ARRAY['HARDWARE'::character varying, 'SOFTWARE'::character varying, 'NETWORK'::character varying, 'OTHER'::character varying])::text[])))` |
| `ck_tickets_not_blank` | CHECK | `CHECK (((title)::text ~ '[^[:space:]]'::text))` |
| `ck_tickets_priority` | CHECK | `CHECK (((priority)::text = ANY ((ARRAY['LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying, 'CRITICAL'::character varying])::text[])))` |
| `ck_tickets_resolution_note` | CHECK | `CHECK ((((status)::text <> ALL ((ARRAY['RESOLVED'::character varying, 'CLOSED'::character varying])::text[])) OR ((resolution_note IS NOT NULL) AND ((resolution_note)::text ~ '[^[:space:]]'::text))))` |
| `ck_tickets_resolved_consistency` | CHECK | `CHECK ((((status)::text = ANY ((ARRAY['RESOLVED'::character varying, 'CLOSED'::character varying])::text[])) = (resolved_at IS NOT NULL)))` |
| `ck_tickets_resolved_order` | CHECK | `CHECK (((resolved_at IS NULL) OR (resolved_at >= created_at)))` |
| `ck_tickets_status` | CHECK | `CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[])))` |
| `ck_tickets_type` | CHECK | `CHECK (((ticket_type)::text = ANY ((ARRAY['INCIDENT'::character varying, 'REQUEST'::character varying])::text[])))` |

### `ticket_comments` (4 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_ticket_comments` | PRIMARY KEY | `PRIMARY KEY (comment_id)` |
| `fk_comments_author` | FOREIGN KEY | `FOREIGN KEY (author_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_comments_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id) REFERENCES support_tickets(ticket_id) ON DELETE RESTRICT` |
| `ck_comments_not_blank` | CHECK | `CHECK (((body)::text ~ '[^[:space:]]'::text))` |

### `ticket_status_history` (6 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_ticket_status_history` | PRIMARY KEY | `PRIMARY KEY (history_id)` |
| `fk_ticket_history_changed_by` | FOREIGN KEY | `FOREIGN KEY (changed_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_ticket_history_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id) REFERENCES support_tickets(ticket_id) ON DELETE RESTRICT` |
| `ck_ticket_history_changed` | CHECK | `CHECK (((old_status)::text IS DISTINCT FROM (new_status)::text))` |
| `ck_ticket_history_new` | CHECK | `CHECK (((new_status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[])))` |
| `ck_ticket_history_old` | CHECK | `CHECK (((old_status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'WAITING'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[])))` |

### `users` (9 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_users` | PRIMARY KEY | `PRIMARY KEY (user_id)` |
| `fk_users_approved_by` | FOREIGN KEY | `FOREIGN KEY (approved_by_id) REFERENCES users(user_id) ON DELETE RESTRICT` |
| `fk_users_employee` | FOREIGN KEY | `FOREIGN KEY (employee_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `uq_users_employee` | UNIQUE | `UNIQUE (employee_id)` |
| `ck_users_account_status` | CHECK | `CHECK (((account_status)::text = ANY ((ARRAY['PENDING'::character varying, 'ACTIVE'::character varying, 'DISABLED'::character varying])::text[])))` |
| `ck_users_approval_pair` | CHECK | `CHECK (((approved_by_id IS NULL) = (approved_at IS NULL)))` |
| `ck_users_failed_attempts` | CHECK | `CHECK ((failed_login_attempts >= 0))` |
| `ck_users_password_bcrypt` | CHECK | `CHECK (((password_hash)::text ~ '^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$'::text))` |
| `ck_users_role` | CHECK | `CHECK (((role)::text = ANY ((ARRAY['ADMIN'::character varying, 'IT_STAFF'::character varying, 'EMPLOYEE'::character varying])::text[])))` |

### `warranty_service_records` (10 kısıt)

| Kısıt | Tür | Tanım |
|---|---|---|
| `pk_warranty_service_records` | PRIMARY KEY | `PRIMARY KEY (warranty_service_id)` |
| `fk_wsr_asset` | FOREIGN KEY | `FOREIGN KEY (asset_id) REFERENCES assets(asset_id) ON DELETE RESTRICT` |
| `fk_wsr_created_by` | FOREIGN KEY | `FOREIGN KEY (created_by_id) REFERENCES employees(employee_id) ON DELETE RESTRICT` |
| `fk_wsr_supplier` | FOREIGN KEY | `FOREIGN KEY (supplier_id) REFERENCES suppliers(supplier_id) ON DELETE RESTRICT` |
| `fk_wsr_ticket` | FOREIGN KEY | `FOREIGN KEY (ticket_id, asset_id) REFERENCES support_tickets(ticket_id, asset_id) ON DELETE RESTRICT` |
| `ck_wsr_cost` | CHECK | `CHECK (((cost IS NULL) OR (cost >= (0)::numeric)))` |
| `ck_wsr_dates` | CHECK | `CHECK (((returned_date IS NULL) OR (returned_date >= sent_date)))` |
| `ck_wsr_description_not_blank` | CHECK | `CHECK ((issue_description ~ '[^[:space:]]'::text))` |
| `ck_wsr_returned_consistency` | CHECK | `CHECK ((((status)::text = 'SENT'::text) = (returned_date IS NULL)))` |
| `ck_wsr_status` | CHECK | `CHECK (((status)::text = ANY ((ARRAY['SENT'::character varying, 'COMPLETED'::character varying, 'REJECTED'::character varying])::text[])))` |

## Indexler

Yalnızca bütünlük için 3 partial unique index vardır; kalan 35 index PK/UNIQUE kısıtlarının otomatik indexleridir. FK sütunlarına performans indexi **bilerek eklenmemiştir**; EXPLAIN ANALYZE ölçümü `VERITABANI_TASARIMI.md` bölüm 12'dedir. Aday indexler `02_indexes.sql` sonundadır.
