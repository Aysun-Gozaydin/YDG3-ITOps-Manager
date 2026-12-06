# Kod Rehberi

Bu belge ITOps Manager kodunda yolunu bulman için. Üç bölüm var:

1. Proje haritası
2. Bir isteğin baştan sona yolculuğu (zimmet örneği)
3. Hangi özellik hangi dosyada, terimler sözlüğü

Ayrıntılı API listesi `BACKEND_MODULLERI.md`'de, veritabanı tasarımı `VERITABANI_TASARIMI.md`'de.

---

## 1. Proje haritası

```
ITOps-Manager/
├── database/              PostgreSQL şeması (her şeyin temeli)
│   ├── 01_schema.sql      22 tablo, PK/FK/UNIQUE/CHECK kısıtları
│   ├── 02_indexes.sql     bütünlük için 3 partial unique index (çift zimmet engeli vb.)
│   ├── 03_views.sql       9 view (aktif zimmetler, açık talepler, garanti durumu...)
│   ├── 04_functions.sql   6 fonksiyon (zimmet/iade/devir, bakım maliyeti, çözüm süresi, bildirim üretimi)
│   ├── 05_triggers.sql    trigger'lar: durum senkronu, geçmiş tabloları, değişmezler (I1-I5)
│   ├── 06_sample_data.sql küçük örnek veri
│   ├── 07_demo_data.sql   12 aya yayılmış sunum verisi (trigger'lar açık, geçmiş tarihli)
│   └── tests/             SQL testleri ve EXPLAIN ANALYZE deneyi
├── backend/               Java 25 + Spring Boot 3.5 (REST API)
│   └── src/main/java/com/itops/manager/
│       ├── config/        güvenlik (rol kuralları), saat, zamanlanmış görev
│       ├── security/      JWT üretimi/doğrulaması, her istekte kullanıcıyı DB'den okuma
│       ├── controller/    HTTP uçları (yalnızca istek alır, servise iletir)
│       ├── service/       iş akışı, yetki ayrıntısı, audit log
│       ├── repository/    JPA depoları (yazma) + query/ (JdbcTemplate ile okuma sorguları)
│       ├── entity/        tabloların Java karşılıkları (API'de doğrudan dönmez)
│       ├── dto/           API'ye giren/çıkan veri biçimleri
│       └── exception/     merkezi hata yönetimi, DB hatasını Türkçe mesaja çevirme
└── frontend/              React 19 + Vite + Tailwind 4
    └── src/
        ├── api/client.js  Axios: tüm istekler /api/v1, JWT başlığı
        ├── auth/          oturum (giriş yapan kullanıcı)
        ├── pages/         her sayfa bir dosya
        ├── components/    sayfaların parçaları (ui/ ortak bileşenler)
        └── lib/           yardımcılar (veri yükleme, form, etiketler, tema)
```

**Katmanlar (CLAUDE.md'deki mimari):**
`React → Axios → REST → Controller → Service → Repository → (JPA | JdbcTemplate) → PostgreSQL`

**Temel ilke:** İş kuralı tek yerde yaşar.
- Veri bütünlüğü kuralları veritabanında (kısıt ve trigger) korunur. Örnekler: tek aktif zimmet, durum geçişleri.
- Rol yetkisi ve satır bazlı görünürlük backend'de uygulanır (`SecurityConfig` + Service). Örnek: çalışan yalnızca kendi verisini görür.
- Arayüz yalnızca gösterir. Bir düğmeyi gizlemek yetki değildir; asıl kontrol backend'dedir.

---

## 2. Bir isteğin yolculuğu: "Cihazı çalışana zimmetle"

Kullanıcı "Zimmetle" penceresinde cihazı ve çalışanı seçip **Kaydet**'e basar. Sırasıyla şunlar olur:

| # | Katman | Dosya | Ne olur? |
|---|---|---|---|
| 1 | React | `components/assignments/AssignmentModals.jsx` (`AssignModal`) | Form verisi toplanır. `api.post('/assignments', { assetId, employeeId, deliveryCondition, notes })` |
| 2 | Axios | `api/client.js` | İsteğe `Authorization: Bearer <JWT>` eklenir. Vite proxy isteği backend'e (8080) iletir. |
| 3 | Güvenlik | `security/JwtAuthenticationFilter.java` | Token doğrulanır. Kullanıcı **her istekte DB'den** okunur, böylece pasif hesap anında engellenir. |
| 4 | Rol kuralı | `config/SecurityConfig.java` | `/api/v1/assignments` yalnızca ADMIN ve IT_STAFF'a açık. Çalışan bu isteği atarsa **403** alır. |
| 5 | Controller | `controller/AssignmentController.java` (`assign`) | `@Valid` ile istek doğrulanır (cihaz ve çalışan zorunlu). Ardından servise iletilir. |
| 6 | Service | `service/AssignmentService.java` (`assign`) | `@Transactional` ile tek bir transaction başlar. Cihaz ve çalışan var mı diye bakılır. |
| 7 | Repository | `repository/query/AssignmentQueryRepository.java` (`assign`) | `SELECT fn_assign_asset(...)` çağrılır. |
| 8 | PostgreSQL fonksiyonu | `database/04_functions.sql` (`fn_assign_asset`) | `assignments` tablosuna tek bir INSERT yapılır. |
| 9 | Trigger (önce) | `05_triggers.sql` (`fn_assignments_before_insert`) | Kontroller: cihaz `AVAILABLE` mı, ortak cihaz değil mi, çalışan aktif mi? Cihaz satırı `FOR UPDATE` ile kilitlenir. |
| 10 | Index | `02_indexes.sql` (`uq_assignments_active_asset`) | Aynı cihazın ikinci aktif zimmeti engellenir: **çift zimmet engeli**. |
| 11 | Trigger (sonra) | `fn_assignments_after_insert` | Cihaz `ASSIGNED` olur, çalışana bildirim yazılır. |
| 12 | Audit | `service/AuditLogService.java` | `audit_logs` tablosuna "kim, ne zaman, hangi kayıt" bilgisi yazılır (ASSIGN). |
| 13 | COMMIT | — | Ertelenmiş constraint trigger'lar cihaz değişmezlerini (I1-I5) denetler. Hepsi tamamsa kalıcı olur. |
| 14 | Cevap | DTO `AssignmentItem` | JSON olarak döner. React listeyi yeniler ve bir toast (bildirim kutusu) gösterir. |

**Bir kural ihlal edilirse ne olur?** Örneğin cihaz zaten zimmetliyse:
1. Trigger `RAISE EXCEPTION` atar ve transaction tamamen geri alınır, yarım kayıt kalmaz.
2. `exception/DatabaseErrorMapper.java` hata mesajındaki ayırt edici parçayı tanır ve Türkçe bir mesaja çevirir.
3. `GlobalExceptionHandler` bunu 409 koduyla döner.
4. Arayüz mesajı formun üstünde gösterir.

---

## 3. Hangi özellik hangi dosyada?

| Özellik | Arayüz | Backend | Veritabanı |
|---|---|---|---|
| Giriş, JWT, parola | `pages/LoginPage.jsx`, `auth/AuthContext.jsx` | `AuthController`, `AuthService`, `security/*` | `users` (bcrypt, kilit alanları) |
| Kullanıcı / hesap onayı | `pages/UsersPage.jsx` | `UserController`, `UserService`, `LastAdminGuard` | `fn_users_guard` |
| Departman / çalışan | `pages/DepartmentsPage.jsx`, `EmployeesPage.jsx` | `DepartmentService`, `EmployeeService` | `fn_employees_deactivate` |
| Cihaz listesi ve detayı | `pages/AssetsPage.jsx`, `AssetDetailPage.jsx`, `components/assets/AssetDetail.jsx` | `AssetController`, `AssetService` (+`AssetValidation`, `AssetSnapshots`), `AssetQueryRepository` | `assets`, `*_specs`, `fn_check_asset_consistency` |
| Konum geçmişi | `components/assets/LocationModal.jsx` | `AssetService.addLocation` (yalnızca ADMIN) | `asset_location_history`, `fn_location_close_previous` |
| Zimmet / iade / devir | `pages/AssignmentsPage.jsx`, `components/assignments/*` | `AssignmentService`, `AssignmentQueryRepository` | `fn_assign_asset`, `fn_return_asset`, `fn_transfer_asset` |
| Zimmet tutanağı | `pages/AssignmentFormPage.jsx` | `GET /assignments/{id}` | `assignments` |
| Destek talepleri | `pages/TicketsPage.jsx`, `components/tickets/*` | `TicketService`, `TicketQueryRepository` | `fn_tickets_guard`, `fn_tickets_history`, `v_open_tickets` |
| Bakım (+takvim, gecikme) | `pages/MaintenancePage.jsx`, `components/maintenance/*` | `MaintenanceService` | `fn_maintenance_*`, `v_maintenance_schedule`, `v_maintenance_due_by_interval` |
| Arıza | `pages/FaultsPage.jsx` | `FaultService` | `fault_records`, `v_repeated_faults` |
| Garanti ve servis | `pages/WarrantyPage.jsx` | `WarrantyServiceRecordService`, `ReportService.warranty` | `v_warranty_status`, `fn_warranty_service_guard` |
| Bildirimler | `pages/NotificationsPage.jsx`, `components/layout/NotificationBell.jsx` | `NotificationService` (`@Scheduled`, her gün 07:00) | `fn_generate_due_notifications` |
| Denetim kayıtları | `pages/AuditLogsPage.jsx` | `AuditLogService` | `audit_logs` (UPDATE/DELETE trigger ile yasak) |
| Dashboard ve raporlar | `pages/DashboardPage.jsx`, `ReportsPage.jsx` | `ReportService`, `ReportQueryRepository` | view'lar, `fn_ticket_resolution_time` |
| Risk skoru | `pages/RiskPage.jsx`, `components/assets/RiskBreakdown.jsx` | `InsightService`, `InsightQueryRepository.riskScores` | CTE zinciri |
| Departman maliyeti | `ReportsPage.jsx` (Maliyet sekmesi) | `InsightQueryRepository.departmentCosts` | `fn_asset_total_maintenance_cost` |
| Cihaz yaşam döngüsü | `components/assets/AssetLifecycleTab.jsx` | `InsightQueryRepository.timeline` | `UNION ALL` (7 tablo) |
| Açık/koyu tema | `lib/theme.js`, `components/layout/ThemeToggle.jsx`, `index.css` | — | — |

**Ortak arayüz bileşenleri** (`components/ui/`):
- `index.jsx`: Button, Card, Badge, StatCard
- `fields.jsx`: form alanları
- `overlays.jsx`: Modal, Drawer, ConfirmDialog, Toast, FormFooter
- `data.jsx`: DataGrid, Tabs, Timeline
- `kit.jsx`: yukarıdaki üç dosyayı tek yerden dışa veren toplama dosyası

**Testler:**
- **Backend:** `backend/src/test/java/…` yolunda; birim ve web katmanı testleri, artı `integration/` altındaki entegrasyon testleri. Entegrasyon testleri yalnızca `iots_manager_test` veritabanında çalışır ve `@Transactional` sayesinde her testten sonra geri alınır. Toplam 169 test.
- **Veritabanı:** `database/tests/vize_db_tests.sql`.

---

## 4. Neden hem JPA hem JdbcTemplate?

- **Yazma (JPA entity veya `fn_*`):** Tek kayıt oluşturma ve güncelleme JPA ile kısa ve güvenli yazılıyor. Zimmet, iade ve devir ise kuralları DB'de toplu tutmak için saklı fonksiyonla yapılıyor.
- **Okuma (JdbcTemplate + SQL):** Raporlar ve listeler JOIN, GROUP BY, CTE ve view kullanıyor. Bunları SQL olarak açıkça yazmak hem daha hızlı hem de sunumda gösterilebilir. Sonuç doğrudan DTO'ya dönüştürülüyor; entity API'ye çıkmıyor.

---

## 5. Sözlük

| Terim | Anlamı |
|---|---|
| **DTO** | API'ye giren/çıkan veri nesnesi. Entity'yi (tabloyu) dışarı açmamak için kullanılır. |
| **Entity** | Bir tablo satırının Java sınıfı (JPA, `@Entity`). |
| **Repository** | Veritabanına erişen katman. JPA deposu veya SQL sorgu sınıfı. |
| **Service** | İş akışı katmanı. Transaction sınırı burasıdır (`@Transactional`). |
| **Transaction** | Ya hep ya hiç: işlemin bir adımı hata verirse önceki adımlar da geri alınır. |
| **Trigger** | Tabloda INSERT/UPDATE olunca DB'nin kendiliğinden çalıştırdığı fonksiyon. |
| **Ertelenmiş (deferred) kısıt** | Kontrolü COMMIT anına bırakılan kural. Ara adımlar geçici olarak tutarsız olabilir, sonuç tutarlı olmak zorundadır. |
| **Değişmez (invariant) I1-I5** | Cihaz durumu ile zimmet ve bakım kayıtlarının her zaman uyumlu olması kuralları. Örnek: ASSIGNED olan cihazın aktif zimmeti olmalı. |
| **View** | Kayıtlı bir SELECT sorgusu. Veri saklamaz, her çağrıda güncel sonucu verir. |
| **CTE** | `WITH ... AS (...)` ile adım adım yazılan sorgu. Risk skoru bu yöntemle hesaplanıyor. |
| **Partial unique index** | Yalnızca belirli satırlarda tekillik. Örnek: `returned_at IS NULL` olan, yani aktif zimmetlerde. |
| **JWT** | İmzalı oturum anahtarı. Yalnızca kullanıcı id'sini taşır; geri kalan bilgiler her istekte DB'den okunur. |
| **Audit log** | Kim, ne zaman, hangi kayıtta ne değiştirdi. Değiştirilemez ve silinemez. |
| **Idempotent** | Tekrar çalıştırılınca sonucu değiştirmeyen işlem. Örnekler: bildirim üretimi, `07_demo_data.sql`. |
| **Satır bazlı görünürlük** | Aynı uçta her kullanıcı yalnızca kendi kayıtlarını görür (EMPLOYEE). |
