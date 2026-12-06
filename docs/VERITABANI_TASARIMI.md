# Veritabanı Tasarımı (v4, vize veritabanı)

**Durum:** SQL dosyaları PostgreSQL 16'da kuruldu ve test edildi (237 otomatik testin 237'si geçti, bkz. bölüm 11). Kullanıcı onayı bekliyor. Henüz Entity, Repository, Service, Controller, JWT veya React kodu yoktur (final aşaması).

## 1. Strateji ve dosya sırası

- **Vize = veritabanı tamam.** Final'de backend (Spring Boot) bu veritabanı üzerine yazılır; şema yeniden tasarlanmaz.
- Tablolar arası tutarlılık kuralları artık **veritabanının kendisinde** korunur (trigger, constraint trigger, partial unique index). Backend hata yapsa veya pgAdmin'den elle SQL çalıştırılsa bile bozuk veri girilemez.
- **Zamanlama değişikliği (dürüstlük notu):** v3'te trigger'lar Aşama 6'ya bırakılmıştı (karar B). "Vize = veritabanı tamam" kararıyla bu işler şimdiye alındı; v3'teki geçici risk (K1, K2, IT personeli, M2) kapandı.

| Sıra | Dosya | İçerik |
|---|---|---|
| 1 | `database/01_schema.sql` | 22 tablo, PK/FK/UNIQUE/CHECK/NOT NULL |
| 2 | `database/02_indexes.sql` | 3 partial unique index (bütünlük) |
| 3 | `database/03_views.sql` | 9 raporlama view'ı |
| 4 | `database/04_functions.sql` | 6 saklı fonksiyon (hesaplama, zimmet, iade, devir, bildirim üretimi) |
| 5 | `database/05_triggers.sql` | 20 trigger fonksiyonu, 37 trigger + 3 ertelenmiş constraint trigger, 2 yardımcı |
| 6 | `database/06_sample_data.sql` | Örnek veri (tek transaction, göreli tarihler) |
| - | `database/99_drop_all.sql` | **Yalnızca geliştirme:** her şeyi siler |
| - | `database/tests/vize_db_tests.sql` | 237 otomatik test |
| - | `database/tests/explain_analyze_demo.sql` | EXPLAIN ANALYZE deneyi |

## 2. İsimlendirme standardı

Tablo ve sütun adları İngilizce `snake_case` (tablolar çoğul); kısıtlar `pk_ / fk_ / uq_ / ck_`; durum değerleri `UPPER_SNAKE_CASE`; Java'da alan `camelCase`, sınıf `PascalCase`. Dokümanlar Türkçe, doküman dosya adları Türkçe kalır.

## 3. Tablolar (22)

| # | Modül | Tablo | Görevi |
|---|---|---|---|
| 1 | Kurum | `departments` | Departmanlar (`is_active`) |
| 2 | Kurum | `employees` | Tüm çalışanlar; ayrılan silinmez, `is_active = false` |
| 3 | Kullanıcı | `users` | Giriş hesabı ve **rol** (`ADMIN/IT_STAFF/EMPLOYEE`, CHECK), hesap durumu, kilit, onay |
| 4 | Satın alma | `suppliers` | Tedarikçiler |
| 5 | Satın alma | `purchases` | Fatura başlığı; bir satın alma birden çok cihaza bağlanır |
| 6 | Envanter | `asset_categories` | Cihaz türü, teknik özellik tablosu türü (`spec_type`), bakım periyodu |
| 7 | Envanter | `assets` | Ortak envanter kartı, **saklanan 5 değerli durum**, garanti, fiziksel durum |
| 8-11 | Envanter | `computer_specs`, `printer_specs`, `network_device_specs`, `monitor_specs` | Türe özel teknik özellikler (1:0..1) |
| 12 | Envanter | `asset_location_history` | Konum geçmişi (bina/kat/oda ayrı); güncel = `valid_to IS NULL` |
| 13 | Zimmet | `assignments` | Zimmet + iade olayları (geçmiş korunur) |
| 14 | Destek | `support_tickets` | Talep (mevcut durum) |
| 15 | Destek | `ticket_comments` | Yorumlar |
| 16 | Destek | `ticket_status_history` | Durum geçmişi (append-only, trigger yazar) |
| 17 | Arıza | `fault_records` | Arıza kaydı; talebe bağlı veya bağımsız |
| 18 | Bakım | `maintenance_records` | Önleyici / düzeltici bakım |
| 19 | Bakım | `maintenance_status_history` | Bakım durum geçmişi (append-only) |
| 20 | Garanti | `warranty_service_records` | Garanti servis geçmişi |
| 21 | Bildirim | `notifications` | Uygulama içi bildirimler |
| 22 | Denetim | `audit_logs` | İşlem geçmişi (değiştirilemez) |

**Toplam sütun 214; kısıt 162** (22 PK, 45 FK, 13 UNIQUE, 82 CHECK); NOT NULL sütun 130 (kısıt sayısına dahil değil). Tam liste: `KISITLAR_VE_ILISKILER.md`. ER diyagramı: `ER_DIYAGRAMI.md`.

**Bilerek tablo yapılmayanlar:** `roles` (3 sabit rol, `users.role` + CHECK yeter), `locations` (bina/kat/oda sütun olarak konum geçmişinde), aksesuar, dosya eki, e-posta kuyruğu (kapsam dışı).

## 4. Rol modeli ve yetkiler

Rol `users.role` alanındadır. **Yetki matrisi veritabanında değil, backend'de (Spring Security, final) uygulanır**; veritabanı yalnızca rolün geçerli değer olmasını ve atama kurallarını (aşağıda) garanti eder.

| Yetki | ADMIN | IT_STAFF | EMPLOYEE |
|---|---|---|---|
| Hesap onayı, kullanıcı/departman/çalışan yönetimi | Evet | Hayır | Hayır |
| Cihaz, zimmet, iade, talep atama, bakım, garanti, satın alma | Evet | Evet (atama kuralı için bkz. 10.1) | Hayır |
| **Cihaz konumu değiştirme** | **Yalnızca Admin** | Hayır | Hayır |
| Talep açma, yorum, kendi cihazlarını/zimmetlerini görme | Evet | Evet | Yalnızca kendi verisi |
| Talep önceliği belirleme | Evet | Evet | Hayır |
| Kurumsal maliyet/personel raporları, audit log | Evet | Teknik raporlar | Hayır |
| Yedekleme / geri yükleme | Evet | Hayır | Hayır |

## 5. Cihaz durumu modeli (v3 -> v4 farkı)

**v3:** `assets.status` yalnızca `ACTIVE/RETIRED`; "bakımda" bilgisi `maintenance_records`'tan türetiliyordu.
**v4 (kullanıcı kararı):** `assets.status` = `AVAILABLE, ASSIGNED, IN_MAINTENANCE, FAULTY, RETIRED`, **saklanır**. Önceki türetme kararı bilerek tersine çevrildi; eski değer `ACTIVE` artık geçersizdir (testle doğrulandı). Saklanan değer hızlı raporlama ve filtre sağlar, bedeli tutarsızlık riskidir; risk aşağıdaki mekanizmalarla kapatılır.

**Değişmezler (her an, COMMIT anında doğrulanır):**

| # | Kural |
|---|---|
| I1 | `RETIRED` cihazın aktif zimmeti ve açık bakımı olamaz. `RETIRED` sonlu durumdur (geri alınmaz). |
| I2 | `IN_MAINTENANCE` ancak ve ancak açık bakım (`IN_PROGRESS`/`WAITING`) varken geçerlidir. |
| I3 | `ASSIGNED` cihazın aktif zimmeti vardır. |
| I4 | Aktif zimmeti olan cihaz `AVAILABLE` olamaz. |
| I5 | Ortak kullanım cihazı (`department_id` dolu) zimmetlenemez. |

Bu kurallar `ertelenmiş (DEFERRABLE INITIALLY DEFERRED) constraint trigger` ile denetlenir: aynı transaction içinde zimmet + durum güncellemesi ara adımda geçici tutarsız olabilir, kural **transaction sonunda** geçerli olmalıdır.

**Otomatik durum geçişleri (trigger, aynı transaction):**

| Olay | Cihaz durumu |
|---|---|
| Zimmet açılır (cihaz `AVAILABLE` olmalı, çalışan aktif olmalı) | `ASSIGNED` |
| Zimmet kapanır (iade) | `ASSIGNED` -> `AVAILABLE` (**hasarlı iade de `AVAILABLE`**, kesinleşmiş kural; hasar `physical_condition = DAMAGED` + açıklama ile kaydedilir, `FAULTY` yetkilinin ayrı kararı). Açık bakım varsa `IN_MAINTENANCE`, zaten `FAULTY` ise `FAULTY` kalır. |
| Bakım açılır (`IN_PROGRESS`/`WAITING`) | `IN_MAINTENANCE` (zimmet sürer; `RETIRED` cihaza bakım açılamaz) |
| Bakım kapanır (`COMPLETED`/`CANCELLED`) | Aktif zimmet varsa `ASSIGNED`, yoksa `AVAILABLE` |
| Manuel değişiklik (Admin/BT) | Serbest, ama I1-I5'i bozuyorsa COMMIT'te reddedilir |

`FAULTY` otomatik atanmaz (arıza kaydı açılması cihazı kendiliğinden `FAULTY` yapmaz); yetkili kişi karar verir. Ortak cihazlar (yazıcı, sunucu) `AVAILABLE` durumda "hizmette" sayılır.

**Eşzamanlılık:** zimmet trigger'ı cihaz satırını `FOR UPDATE` ile kilitler; iki oturum aynı cihazı aynı anda zimmetlerse ikincisi birincinin COMMIT'ini bekler ve "durumu ASSIGNED" hatasıyla reddedilir (gerçek iki oturumlu testle doğrulandı).

## 6. Akışlar

**Zimmet:** `fn_assign_asset` -> `assignments` satırı (teslim eden, teslim durumu, çalışan onayı `acknowledged_at`). **İade:** `fn_return_asset` -> iade alanları ya hep dolu ya hep boş (`returned_at, returned_by_id, return_type, return_condition`), hasarlı iadede `damage_description` zorunlu; iade edilmiş kayıt dondurulur. **Devir:** `fn_transfer_asset` iade (`TRANSFER`) + yeni zimmeti **tek transaction**'da yapar; ikinci adım hata verirse ilki de geri alınır (testle doğrulandı).

**Destek talebi:** `OPEN -> IN_PROGRESS -> WAITING <-> IN_PROGRESS -> RESOLVED -> CLOSED`; `OPEN/IN_PROGRESS/WAITING -> CLOSED` (iptal) serbest. **Talep yeniden açılmaz** (spec). Açılış `OPEN` olmalı; `IN_PROGRESS/WAITING` için atanan kişi zorunlu; `RESOLVED/CLOSED` için çözüm/kapanış notu zorunlu; `resolved_at` otomatik. Durum geçmişi (`NULL -> OPEN` dahil) trigger ile aynı transaction'da yazılır, böylece `support_tickets.status` ile geçmişin son satırı **her zaman** aynıdır. Atanan kişi aktif `IT_STAFF` olmalıdır.

**Bakım:** `PLANNED -> IN_PROGRESS <-> WAITING -> COMPLETED`; `CANCELLED` her açık durumdan. Kapanan kayıt değişmez. Tür: `PREVENTIVE`/`CORRECTIVE` (v3'teki REPAIR/UPGRADE birleştirildi). Maliyet, parça, yapılan işlem, garanti kapsamı (`covered_by_warranty`), atanan personel tutulur; talebe ve arıza kaydına bağlanabilir (aynı cihaz olmak zorunda, bileşik FK).

**Arıza kaydı:** tür, önem, açıklama, tespit tarihi (`reported_at`), neden (`cause`), yapılan işlem (`action_taken`), sonuç (`resolution_note`); `OPEN/INVESTIGATING/RESOLVED/UNRESOLVED`. Talebe bağlıysa talep aynı cihaza ait olmalıdır (bileşik FK `(ticket_id, asset_id)`); bağımsız kayıt `ticket_id = NULL`.

**Garanti:** başlangıç/bitiş birlikte vardır veya hiç yoktur. Servis kaydı "garanti kapsamında" işaretliyse gönderim tarihi garanti süresi içinde olmalıdır (trigger). `fn_generate_due_notifications` bitime 60 gün (WARNING) ve 30 gün (CRITICAL) kala bildirim üretir.

**Çalışan/hesap:** çalışan pasife alınırken iade edilmemiş zimmeti varsa **engellenir**; hesabı otomatik `DISABLED` olur; yeniden aktifleştirme hesabı otomatik açmaz. Hesap `PENDING -> ACTIVE` için başka bir aktif ADMIN onayı gerekir; pasif çalışanın hesabı `ACTIVE` olamaz.

## 7. Normalizasyon ve model kararları

- **Türetilen veri saklanmaz:** cihaz kullanım türü (PERSONAL/SHARED/UNASSIGNED) view'dan türetilir; satın alma toplam tutarı cihaz fiyatlarından hesaplanır. İstisna bilinçli: cihaz durumu saklanır (kullanıcı kararı) ve trigger ile senkron tutulur.
- **Teknik özellikler (supertype/subtype):** `assets` + türe özel 4 tablo. `assets.spec_type` kategorinin kopyasıdır ve bileşik FK ile kategoriyle tutarlıdır; spec tablolarının `(asset_id, spec_type)` bileşik FK'si ve sabit `spec_type` CHECK'i sayesinde yazıcı cihazına bilgisayar özelliği eklenemez (testli). Spec satırının varlığı zorunlu tutulmadı (açık nokta, bölüm 10).
- **Olay modelleri:** zimmet ve bakım "durum alanı" değil olay kaydıdır; tek aktif/açık kayıt kuralı partial unique index iledir.
- **Geçmiş:** talep ve bakım için durum + geçmiş birlikte tutulur. Konum geçmişinde güncel konum `valid_to IS NULL`; yeni konum eklenince önceki otomatik kapanır.
- **Silme politikası:** tüm FK `ON DELETE RESTRICT` (v3'teki tek CASCADE kaldırıldı); ana kayıtlar (cihaz, çalışan, kullanıcı, zimmet, talep, arıza, bakım, garanti servisi, konum) `DELETE` trigger'ı ile fiziksel silinemez; geçmiş ve audit tabloları `UPDATE/DELETE/TRUNCATE`'e kapalıdır.
- **Rol:** `users.role` + CHECK; ayrı tablo yok. `employees.is_it_staff` **kaldırıldı**; IT personeli = aktif `IT_STAFF` kullanıcısı.
- **E-posta:** küçük harf CHECK (`email = lower(email)`); Türkçe locale'de `lower('INFO@X.COM')` = `ınfo@x.com` tuzağı nedeniyle `lower(email)` unique index kullanılmadı, Java'da `toLowerCase(Locale.ROOT)`.
- **`updated_at`:** `DEFAULT now()` UPDATE'te çalışmaz; trigger ile (değer elle değiştirilmediyse) `now()` yazılır.

## 8. SQL teknikleri ve çözdükleri problem

| Teknik | Nerede | Çözdüğü gerçek problem |
|---|---|---|
| PK / FK | Tüm tablolar | Her kayıt tekil, yetim kayıt (geçmişi olan cihazı silmek) imkânsız (RESTRICT) |
| Bileşik FK | `fault/maintenance/warranty -> tickets`, `assets -> asset_categories`, spec tabloları | Başka cihazın talebine arıza/bakım bağlama ve yanlış türde teknik özellik imkânsız |
| UNIQUE / partial unique | `asset_tag`, `serial_number`, `(supplier_id, invoice_number)`, 3 partial index | Çift envanter etiketi, aynı fatura, çift aktif zimmet, çift açık bakım, çift güncel konum |
| CHECK | 82 kısıt | Geçersiz durum/tür, negatif maliyet, tarih sırası, "ya hep ya hiç" alanlar, boş metin |
| NOT NULL / DEFAULT | 130 sütun | Zorunlu bilgi; durum `AVAILABLE`, talep `OPEN` doğar |
| Trigger | `05_triggers.sql` | Durum senkronu, geçmiş yazımı, geçiş kuralı, append-only, silme yasağı, bildirim |
| Constraint trigger (deferred) | `ctrg_*` | Durum değişmezleri I1-I5'i transaction sonunda zorlar |
| Transaction | `fn_transfer_asset`, tüm trigger zincirleri | Yarım devir / yarım zimmet bırakmaz |
| Stored Function | `04_functions.sql` | Toplam bakım maliyeti, çözüm süresi, zimmet/iade/devir, idempotent bildirim üretimi |
| VIEW | `03_views.sql` | Tekrarlayan rapor sorgularını tek isimde toplar, çalışan ekranı `employee_id` ile filtreler |
| JOIN | `v_active_assignments`, `v_open_tickets` | 5-6 tablodan okunabilir liste |
| GROUP BY / HAVING | `v_it_staff_workload`, `v_repeated_faults` | Personel iş yükü; 180 günde 2+ arızalı cihazlar |
| Alt sorgu / CTE | `v_department_asset_distribution`, `v_maintenance_due_by_interval` | Cihaz sınıflandırma; "periyodik bakımı kimin ne zaman gelecek" |
| EXPLAIN ANALYZE | bölüm 12 | Index kararını ölçüme dayandırır |

**View'lar (9):** `v_active_assignments`, `v_open_tickets`, `v_warranty_status`, `v_department_asset_distribution` (Kişisel / Ortak Kullanım / Atanmamış), `v_asset_current_location`, `v_maintenance_schedule`, `v_maintenance_due_by_interval`, `v_it_staff_workload`, `v_repeated_faults`.

**Fonksiyonlar:** `fn_asset_total_maintenance_cost`, `fn_ticket_resolution_time`, `fn_assign_asset`, `fn_return_asset`, `fn_transfer_asset`, `fn_generate_due_notifications` (+ yardımcı `fn_assert_it_staff`, `fn_check_asset_consistency`).

## 9. Kullanıcının koruma kuralları: hangi mekanizma garanti ediyor?

| Kural | Mekanizma |
|---|---|
| Tek kurum, 3 rol | `ck_users_role` |
| Çalışan yalnızca kendi verisini görür | **Backend** (veritabanında satır düzeyi güvenlik yok); `employee_id` filtreli view/sorgular |
| Cihaz silinmez, emekliye ayrılır | `trg_assets_no_delete` + `RETIRED` durumu (sonlu) |
| Ayrılan çalışan silinmez, pasife alınır | `trg_employees_no_delete`, pasifleştirme trigger'ı |
| Zimmet geçmişi korunur | olay modeli + `trg_assignments_no_delete` + iade edilmiş kayıt dondurma |
| Talep durum geçmişi | `ticket_status_history` + trigger + append-only |
| Bakım/onarım geçmişi | `maintenance_records` + `maintenance_status_history` |
| Arıza talebe bağlı veya bağımsız | nullable `ticket_id` + bileşik FK |
| Tedarikçi/satın alma ayrı, 1 satın alma : N cihaz | `suppliers`, `purchases`, `assets.purchase_id` |
| Garanti + garanti servis geçmişi | `assets.warranty_*`, `warranty_service_records` |
| Konum geçmişi | `asset_location_history` + `uq_location_current_asset` |
| Bildirimler DB'de | `notifications` (+ dedup) |
| Audit log değiştirilemez | trigger (sahip dahil herkese kapalı) + uygulama rolüne yalnızca INSERT/SELECT (testli) |
| Konum yalnızca Admin değiştirir | **Backend** (DB yalnızca geçmişi korur) |
| Aksesuar, dosya yükleme, e-posta, gerçek zamanlı bildirim yok | Şemada yok |

## 10. Açık noktalar ve onayınızı bekleyen kararlar

1. **Atanabilirlik:** talep ve bakım yalnızca aktif **`IT_STAFF`**'a atanabilir (v3'teki "IT personeli" kuralının karşılığı). Admin'e atama **reddedilir**. Admin de talep çözecekse kural `role IN ('ADMIN','IT_STAFF')` yapılmalıdır (tek satır). **Karar sizin.**
2. **`RETIRED` sonlu durum**, talep `CLOSED` sonlu ve **yeniden açılmaz**; hatalı kayıt için DBA müdahalesi gerekir.
3. **Pasife alma:** iade edilmemiş zimmeti olan çalışan pasife alınamaz (önce iade). Spec'te yazmıyordu, tutarlılık için eklendi.
4. **`FAULTY` otomatik atanmaz;** arıza kaydı açıldığında cihaz durumu değişmez (yetkili karar verir). İstenirse trigger eklenebilir.
5. **Bakım iptalinde** `FAULTY` bilgisi kaybolabilir (cihaz `AVAILABLE`/`ASSIGNED`'a döner); yetkili gerekirse tekrar `FAULTY` yapar.
6. **Aktör alanları:** `support_tickets.updated_by_id` ve `maintenance_records.updated_by_id` değişikliği yapan kişi ile **backend tarafından** güncellenmelidir; aksi halde geçmişe önceki kişi yazılır. Audit log kayıtlarını da backend yazar (DB kimin yaptığını bilmez).
7. **Teknik özellik satırı zorunlu değil:** kategorisi `COMPUTER` olan cihaz özellik satırı olmadan da eklenebilir (zorunlu kılmak sample/test akışını zorlaştırır).
8. **Bildirim alıcısı** kullanıcıdır (`users`); "role bildirim" kullanıcılara çoğaltılarak yapılır.
9. Rol bazlı yetkiler, satır bazlı görünürlük, "çalışan öncelik belirleyemez" ve "konum yalnızca Admin" kuralları **backend** işidir (final).
10. Hasarlı iade sonrası cihaz `AVAILABLE` olur (kesinleşmiş kural); zimmetlenmeden önce yetkilinin `FAULTY` yapması gerekir (arıza gibi).

## 11. Test sonuçları (gerçek çalıştırma, PostgreSQL 16.15)

`database/tests/vize_db_tests.sql`: **237 test, 237 geçti, 0 kaldı.** Her test kendi alt-transaction'ında çalışır ve geri alınır; test sonunda satır sayılarının başlangıçla aynı olduğu doğrulanır.

| Grup | Test | Kapsam |
|---|---|---|
| KATALOG | 7 | 22 tablo, PK, RESTRICT, view, partial index, `roles` yok |
| DEP/EMP/USR | 26 | UNIQUE, CHECK, FK, e-posta küçük harf, hesap onayı, pasife alma, silme yasağı |
| SUP/PUR/CAT | 9 | tedarikçi, fatura tekilliği, kategori |
| AST | 23 | cihaz kısıtları ve durum değişmezleri (deferred) |
| SPEC | 13 | türe özel tablolar, bileşik FK |
| LOK | 7 | tek güncel konum, geçmiş değişmezliği |
| ZMT | 24 | zimmet kuralları, iade, devir atomikliği |
| BKM | 29 | bakım geçişleri, açık bakım tekilliği, cihaz durum senkronu |
| TKT | 33 | talep geçişleri, geçmiş zinciri, bildirimler |
| ARZ / GRN | 13 / 9 | arıza ve garanti servisi |
| BLD / AUD | 12 / 9 | bildirim, idempotentlik, audit değişmezliği ve rol yetkisi |
| FN / VIEW / INV | 4 / 12 / 7 | fonksiyonlar, view'lar, genel değişmezler |

**Ek doğrulamalar:** (a) `99_drop_all.sql` sonrası 0 tablo/view/fonksiyon, yeniden kurulum ve 237/237; (b) 01-05 boş veritabanında hatasız; (c) **mutasyon testi:** durum constraint trigger'ları, açık bakım indexi ve talep guard'ı kasıtlı kaldırılınca 22 test düştü, yani testler gerçekten hata yakalıyor; (d) **eşzamanlılık:** iki psql oturumuyla aynı cihaz aynı anda zimmetlenince ikinci oturum ~2,5 sn bekleyip reddedildi, cihazda tek aktif zimmet kaldı (elle çalıştırıldı, otomatik test dosyasında değil).

**İlk koşuda 3 test düştü** (hepsi test hatasıydı, veritabanı hatası değil): büyük/küçük harf farkı, PostgreSQL'in aynı anda ihlal edilen iki CHECK'ten adca ilkini raporlaması (`ck_maintenance_started` < `ck_maintenance_status`), ve volatile fonksiyonun aynı sorgunun snapshot'ında görünmemesi. Düzeltilip yeniden koşuldu.

## 12. EXPLAIN ANALYZE (gerçek ölçüm, 300.000 talep)

| Sorgu | Index yok | Index var |
|---|---|---|
| Bir çalışanın talepleri (`requester_id`) | Parallel Seq Scan, 12,5 ms | Bitmap Index Scan, 0,17 ms |
| Son 7 günün açık + kritik talepleri | Parallel Seq Scan, 20,1 ms | Partial index, 1,07 ms |

Küçük veride fark önemsizdir; büyüdükçe artar. Bu yüzden FK/performans indexleri **şimdi eklenmedi** (karar korunuyor); aday indexler `02_indexes.sql` sonunda listelidir ve bu ölçüme göre final'de eklenecektir. Süreler makineye bağlıdır; oranlar anlamlıdır.

## 13. Sınırlar (doğrulanmamış / yapılmamış)

- Spring Boot, JPA ve `ddl-auto=validate` bu ortamda çalıştırılmadı (Maven Central erişimi yok); yalnızca SQL doğrulandı.
- Testler `postgres` süper kullanıcısıyla çalışır (`session_replication_role` ile trigger devre dışı senaryoları için); gerçek uygulama rolü final aşamasında oluşturulacaktır.
- Yedekleme/geri yükleme (`pg_dump`) denenmedi (final).
- Örnek veri 10 çalışan / 15 cihaz ölçeğindedir; performans karşılaştırması ayrı sentetik veriyle yapıldı.
