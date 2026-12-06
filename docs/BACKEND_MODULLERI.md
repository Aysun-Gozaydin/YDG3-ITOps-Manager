# Backend Modülleri (API referansı)

Tarih: 2026-11-16. Tüm yollar `/api/v1` ile başlar. Kimlik: `Authorization: Bearer <JWT>` (`POST /auth/login`).
Hata cevabı her yerde aynıdır: `{timestamp, status, error, message, path, fieldErrors?}`.

## 0. Ortak kurallar

- **Katmanlar:** Controller → Service → Repository → PostgreSQL. Entity API'de dönmez; DTO'lar `dto/*Dtos.java`
  dosyalarında modül başına iç içe `record` olarak tutulur.
- **Yazma:** JPA entity (FK'ler düz id) veya saklı fonksiyon (`fn_assign_asset`, `fn_return_asset`, `fn_transfer_asset`,
  `fn_generate_due_notifications`). **Okuma:** `repository/query/*QueryRepository` (NamedParameterJdbcTemplate,
  JOIN/view sorgusu → DTO).
- **Sayfalama:** `?page=0&size=20&sort=alan,asc|desc` → `{content, page, size, totalElements, totalPages}`.
  Sıralama alanı beyaz listeden SQL sütununa çevrilir; listede olmayan alan yok sayılır. `size` en fazla 100.
- **İş kuralları DB'de:** trigger/CHECK/UNIQUE ihlalleri `DatabaseErrorMapper` ile Türkçe mesaja ve doğru HTTP koduna
  çevrilir (kısıt adı → fonksiyon adı → mesaj parçası → SQLState). COMMIT anında patlayan ertelenmiş trigger da çevrilir.
- **Aktör:** `assigned_by_id`, `updated_by_id`, `changed_by_id`, `created_by_id` oturumdaki kullanıcının çalışan
  id'sidir (`AuthenticatedUser.employeeId`). Audit log `actor_user_id` kullanıcı id'sidir.
- **Audit log:** önemli işlemler aynı transaction'da `audit_logs`'a yazılır (`AuditLogService`, MANDATORY).
- **Rol matrisi:** `SecurityConfig` (endpoint) + Service (satır bazlı görünürlük). EMPLOYEE yalnızca kendi verisini görür.

## 1. Cihaz (Asset) — `AssetController`, `AssetService`

| Metot | Yol | Rol | Açıklama |
|---|---|---|---|
| GET | `/assets?status&categoryId&departmentId&holderId&q&page&size&sort` | ADMIN, IT | Sayfalı liste (sahibi, konum, garanti durumu) |
| GET | `/assets/my` | Herkes | Çağıranın üzerindeki cihazlar |
| GET | `/assets/{id}` | Herkes* | Detay (specs, konum, satın alma, toplam bakım maliyeti). *EMPLOYEE yalnızca kendine zimmetli, fiyatsız |
| POST | `/assets` | ADMIN, IT | Oluştur (+ `specs` aynı transaction'da) → 201 |
| PUT | `/assets/{id}` | ADMIN, IT | Güncelle (kategori/durum hariç) |
| PUT | `/assets/{id}/specs` | ADMIN, IT | Teknik özellik upsert (kategori türüne göre) |
| PATCH | `/assets/{id}/status` | ADMIN, IT | `AVAILABLE`/`FAULTY`/`RETIRED` (elle) |
| GET | `/assets/{id}/locations` | ADMIN, IT | Konum geçmişi |
| POST | `/assets/{id}/locations` | **Yalnızca ADMIN** | Yeni konum (bina/kat/oda); önceki trigger ile kapanır |
| GET | `/assets/{id}/assignments` | ADMIN, IT | Zimmet geçmişi |

Örnek istek:
```json
POST /api/v1/assets
{"assetTag":"A-0100","categoryId":1,"brand":"Lenovo","model":"T14","purchaseId":1,"purchasePrice":42000,
 "warrantyStartDate":"2026-11-01","warrantyEndDate":"2028-11-01",
 "specs":{"computerKind":"LAPTOP","cpu":"i7","ramGb":32,"storageType":"NVME"}}
→ 201 {"assetId":16,"assetTag":"A-0100","status":"AVAILABLE","supplierName":"Anadolu Bilişim Ltd.",
       "warrantyState":"ACTIVE","specs":{"computerKind":"LAPTOP","ramGb":32,...},...}
```
Hatalar: tekrar etiket 409, ASSIGNED elle 400, zimmetli cihazı elle değiştirme 409, IT konum 403, yanlış tür spec 400.

## 2. Kategori, tedarikçi, satın alma — `AssetCategoryController`, `ProcurementController`, `CatalogService`

| Metot | Yol | Rol |
|---|---|---|
| GET | `/asset-categories` | Herkes (cihaz sayısıyla) |
| POST, PUT | `/asset-categories`, `/asset-categories/{id}` | ADMIN, IT (cihaz varken `specType` değişmez → 409) |
| GET | `/suppliers?q&active` | ADMIN, IT |
| POST, PUT | `/suppliers`, `/suppliers/{id}` | Yalnızca ADMIN |
| GET | `/purchases?supplierId&q&page`, `/purchases/{id}` | ADMIN, IT (toplam tutar cihaz fiyatlarından) |
| POST | `/purchases` | Yalnızca ADMIN (`{supplierId, invoiceNumber, purchaseDate, notes}`) |

## 3. Zimmet — `AssignmentController`, `AssignmentService`

| Metot | Yol | Rol | Açıklama |
|---|---|---|---|
| GET | `/assignments?active&employeeId&assetId&q&page` | ADMIN, IT | `active=true` → `v_active_assignments` |
| GET | `/assignments/my` | Herkes | Kendi zimmetleri (aktifler önce) |
| GET | `/assignments/{id}` | Herkes* | *EMPLOYEE yalnızca kendi |
| POST | `/assignments` | ADMIN, IT | `fn_assign_asset` → 201 |
| POST | `/assignments/{id}/return` | ADMIN, IT | `fn_return_asset`; cihaz AVAILABLE; `markFaulty:true` ayrıca FAULTY |
| POST | `/assignments/{id}/transfer` | ADMIN, IT | `fn_transfer_asset` (iade + yeni zimmet tek transaction) → 201 |
| POST | `/assignments/{id}/acknowledge` | Herkes* | *Yalnızca zimmetin sahibi; idempotent |
| GET | `/employees/{id}/assignments` | Herkes* | *EMPLOYEE yalnızca kendisi |

```json
POST /api/v1/assignments {"assetId":16,"employeeId":9,"deliveryCondition":"NEW","notes":"Şarj aleti ile"}
→ 201 {"assignmentId":10,"assetTag":"DEMO-0001","assetStatus":"ASSIGNED","employeeName":"Hasan Koç",...}
POST /api/v1/assignments {"assetId":16,"employeeId":4}   (aynı cihaza ikinci zimmet)
→ 409 {"message":"Cihaz zimmetlenemez: yalnızca AVAILABLE (kullanılabilir) durumdaki cihaz zimmetlenebilir"}
POST /api/v1/assignments/10/return {"returnCondition":"DAMAGED"}
→ 400 {"message":"Hasarlı (DAMAGED) iadede hasar açıklaması zorunludur"}
```

## 4. Destek talebi — `TicketController`, `TicketService`

| Metot | Yol | Rol | Açıklama |
|---|---|---|---|
| GET | `/tickets?status&open&priority&category&assigneeId&unassigned&mine&requesterId&assetId&q&page` | Herkes* | *EMPLOYEE için `requester` zorla kendisi |
| GET | `/tickets/{id}` | Herkes* | Talep + yorumlar + durum geçmişi + `fn_ticket_resolution_time` |
| POST | `/tickets` | Herkes | EMPLOYEE `priority` gönderirse 403; yalnızca kendi zimmetli cihazını bağlar |
| PATCH | `/tickets/{id}` | ADMIN, IT | Sınıflandırma: `priority`, `category`, `ticketType` |
| PATCH | `/tickets/{id}/assign` | ADMIN, IT | `{assigneeId}`; yalnızca aktif IT_STAFF (DB) — ADMIN atanamaz |
| PATCH | `/tickets/{id}/status` | ADMIN, IT | `{status, note}`; RESOLVED/CLOSED'da `note` zorunlu; geçişler DB'de; yeniden açma yok |
| POST | `/tickets/{id}/comments` | Herkes* | `{body}`; kapalı talepte 409 |
| GET | `/tickets/workload` | ADMIN, IT | `v_it_staff_workload` |

## 5. Bakım, arıza, garanti servis — `MaintenanceController`, `MaintenanceService` (ADMIN, IT)

| Metot | Yol | Açıklama |
|---|---|---|
| GET | `/maintenance?status&open&type&assetId&assigneeId&mine&from&to&q&page` | `from/to` takvim aralığı |
| GET/POST/PUT | `/maintenance`, `/maintenance/{id}` | Oluştur (PLANNED), ayrıntı güncelle (maliyet, parça, garanti kapsamı) |
| PATCH | `/maintenance/{id}/status` | Geçişler DB'de; IN_PROGRESS → cihaz IN_MAINTENANCE, kapanınca ASSIGNED/AVAILABLE |
| GET/POST/PUT | `/faults`, `/faults/{id}` | Arıza: tür, önem, neden, işlem, sonuç; kapanınca değişmez |
| GET/POST | `/warranty-services` | Garanti servis kaydı (garanti kapsamı tarihi DB'de kontrol) |
| PATCH | `/warranty-services/{id}/complete` | `{status: COMPLETED|REJECTED, returnedDate, cost, resultNote}` |

## 6. Raporlar — `ReportController`, `ReportService`

| Yol | Rol | Kaynak |
|---|---|---|
| `/reports/me` | Herkes | Kendi özeti (cihaz, açık talep, onay bekleyen, okunmamış bildirim) |
| `/reports/overview` | ADMIN, IT | Dashboard: özet sayılar, durum, departman dağılımı, garanti, açık talepler, bakım takvimi, tekrarlayan arıza, iş yükü, 6 aylık trend |
| `/reports/inventory`, `/tickets`, `/maintenance`, `/warranty?state` | ADMIN, IT | `v_department_asset_distribution`, `v_warranty_status`, `v_open_tickets`, `v_it_staff_workload`, `v_maintenance_schedule`, `v_maintenance_due_by_interval`, `v_repeated_faults`, `fn_ticket_resolution_time` |
| `/reports/costs`, `/reports/recent-activity` | Yalnızca ADMIN | `fn_asset_total_maintenance_cost`, departman cihaz değeri, son audit kayıtları |

## 7. Bildirim ve denetim — `NotificationController`, `NotificationService`

| Metot | Yol | Rol |
|---|---|---|
| GET | `/notifications?unread&severity&type&page` | Herkes (yalnızca kendi) |
| GET | `/notifications/unread-count` | Herkes |
| PATCH | `/notifications/{id}/read` | Herkes (başkasınınki 404) |
| POST | `/notifications/read-all` | Herkes |
| POST | `/notifications/generate` | Yalnızca ADMIN (`fn_generate_due_notifications`, idempotent) |
| GET | `/audit-logs?actorUserId&action&entityType&entityId&from&to&page`, `/audit-logs/entity-types` | Yalnızca ADMIN |

Zamanlanmış üretim: her gün `app.notifications.cron` (varsayılan `0 0 7 * * *`) → `NotificationService.scheduledGenerate`.

## 8. Önceki modüller

Kimlik doğrulama ve kullanıcılar: `docs/AUTHENTICATION_AND_USER.md`. Çalışan ve departman: `docs/EMPLOYEE_AND_DEPARTMENT.md`.
Bu oturumda eklenen audit yazımları: hesap açma (CREATE), rol (ROLE_CHANGE), hesap durumu (STATUS_CHANGE),
giriş (LOGIN_SUCCESS / LOGIN_FAILED, neden kodu; parola asla yazılmaz).

## 9. Testler

`mvn -o clean test` → 166 test (yalnızca `iots_manager_test`). Entegrasyon sınıfları: `InventoryIntegrationTest`,
`AssignmentIntegrationTest`, `TicketIntegrationTest`, `ReportIntegrationTest`, `MaintenanceIntegrationTest`,
`NotificationAuditIntegrationTest` (+ önceki Auth, EmployeeDepartment, Asset). Ortak taban: `IntegrationTestBase`.
Not: Testler `@Transactional`'dır ve COMMIT olmaz; ertelenmiş tutarlılık trigger'ı uçtan uca senaryoda
(gerçek HTTP, `docs/ILERLEME.md` Faz 7) doğrulandı.
