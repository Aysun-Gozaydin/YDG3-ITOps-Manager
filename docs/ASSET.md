# Cihaz (Asset) Modülü

Tarih: 2026-11-16. Durum: kod yazıldı; birim, WebMvc ve PostgreSQL entegrasyon testleri geçti (`mvn -o clean test`: 127/127, `iots_manager_test`). Çalışan uygulamada Postman ile elle denenmedi.

## 1. Endpoint'ler

| Metot | Yol | Kim | Not |
|---|---|---|---|
| GET | `/api/v1/assets?status=&categoryId=&departmentId=` | ADMIN, IT_STAFF | Filtreler isteğe bağlı |
| GET | `/api/v1/assets/my` | Herkes | Çağıranın şu an zimmetindeki cihazlar |
| GET | `/api/v1/assets/{id}` | Herkes | EMPLOYEE yalnızca kendine zimmetli cihazı görür (aksi 403), fiyat gizli |
| POST | `/api/v1/assets` | ADMIN, IT_STAFF | Cihaz `AVAILABLE` doğar; `spec_type` kategoriden kopyalanır |
| PUT | `/api/v1/assets/{id}` | ADMIN, IT_STAFF | Kategori ve durum burada değişmez |
| PATCH | `/api/v1/assets/{id}/status` | ADMIN, IT_STAFF | `{"status":"AVAILABLE|FAULTY|RETIRED"}` |
| GET | `/api/v1/asset-categories` | Herkes | Salt okunur |

Silme endpoint'i yok (cihaz `RETIRED` yapılır; DB'de `trg_assets_no_delete`).

## 2. Kurallar (makul varsayımlar, itiraz edilirse değişir)

- **Elle durum:** yalnızca `AVAILABLE`, `FAULTY`, `RETIRED`. `ASSIGNED`/`IN_MAINTENANCE` zimmet ve bakım trigger'larıyla atanır (400). Zimmetli veya bakımdaki cihazın durumu elle değişmez (409). `RETIRED` sonludur (409; DB: `fn_assets_guard`).
- **Ortak cihaz:** `departmentId` doluysa cihaz departmana aittir ve kişiye zimmetlenemez. Zimmetli cihaz ortak yapılamaz (409). Pasif departman seçilemez (409, yalnızca Service).
- **Kategori** oluşturmadan sonra değişmez (yalnızca Service; teknik özellik tablosu türü kategoriye bağlı).
- **Fiyat** EMPLOYEE'ye gösterilmez (kurumsal maliyet verisi).
- Boş seri numarası `NULL` olur (UNIQUE birden çok `NULL`a izin verir). Etiket ve seri tekil (409).
- Garanti tarihleri ya ikisi birden ya hiç; bitiş ≥ başlangıç (400; DB CHECK ile aynı kural).
- `@DynamicUpdate`: güncelleme yalnızca değişen sütunları yazar; trigger'ın yazdığı `status`'un üzerine eski değer yazılmaz.

## 3. Audit log (ilk kullanım)

`AuditLogService.record(...)` iş işlemiyle **aynı transaction'da** (`MANDATORY`) yazar: işlem geri alınırsa log da geri alınır.

| İşlem | action | old_values | new_values |
|---|---|---|---|
| Oluşturma | `CREATE` | NULL | Tüm alanlar |
| Güncelleme (gerçek değişiklik varsa) | `UPDATE` | Önceki alanlar | Yeni alanlar |
| Elle durum | `STATUS_CHANGE` | `{"status": eski}` | `{"status": yeni}` |

`AuditLog` entity'si `@Immutable`; DB'de de UPDATE/DELETE/TRUNCATE trigger ile kapalı.

## 4. Testler

- `AssetServiceTest` (Mockito, 15) ve `AssetWebMvcTest` (rol matrisi, 5): geçti.
- `AssetIntegrationTest` (5, yalnızca `iots_manager_test`): 2026-11-16 çalıştırıldı, 5/5 geçti. `ddl-auto=validate` (Asset, AuditLog, `audit_logs` JSONB) da doğrulandı. Yeniden çalıştırmak için:
  ```
  cd backend
  DB_USERNAME=postgres DB_PASSWORD=... mvn -o clean test
  ```
  Entity eşlemesinin (`ddl-auto=validate`, `audit_logs` JSONB) DB ile uyumu da bu testle doğrulanır.

## 5. Bilinen eksikler

- Zimmet (Assignment) entity'si yok; zimmet sorguları şimdilik native SQL. Sıradaki adım.
- `purchase_id`, teknik özellik tabloları, konum geçmişi eşlenmedi (final B bölümü).
- Kategori ekleme/düzenleme endpoint'i yok (kategoriler SQL ile yüklenir).
- Sayfalama yok.
