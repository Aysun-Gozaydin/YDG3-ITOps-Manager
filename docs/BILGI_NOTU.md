# Bilgi Notu: Aşama 1 (Proje İskeleti)

## Klasörlerin görevleri

| Klasör / Dosya | Görevi |
|---|---|
| `backend/` | Java + Spring Boot uygulaması burada. |
| `backend/src/main/java/` | Uygulama kodları (`com.itops.manager` paketi). |
| `backend/src/main/resources/` | Ayar dosyaları (`application.properties`). |
| `backend/src/test/` | Test kodları. |
| `backend/pom.xml` | Maven yapılandırması: bağımlılıklar, Java sürümü, derleme ayarları. |
| `database/` | SQL şema ve örnek veri dosyaları (Aşama 2-3'te dolacak). |
| `reports/` | Rapor sorguları ve çıktıları (Aşama 5'te dolacak). |
| `docs/` | Dokümantasyon. |
| `.gitignore` | Git'in takip etmeyeceği dosyalar (`target/`, `.vscode/` vb.). |

`database/` ve `reports/` içindeki `.gitkeep` dosyaları, boş klasörlerin Git'e eklenebilmesi içindir.

## Maven (pom.xml)

Maven, bağımlılıkları indirir ve projeyi derler.

- **parent:** `spring-boot-starter-parent` 3.5.6. Spring kütüphanelerinin uyumlu sürümlerini bizim yerimize belirler; bağımlılıklara tek tek sürüm yazmayız.
- **java.version = 25:** Derleyiciye Java 25 kullanmasını söyler.
- **spring-boot-starter-web:** REST API için gerekli (Tomcat + Spring MVC).
- **spring-boot-starter-test:** JUnit ve Spring test araçları.
- **spring-boot-maven-plugin:** Uygulamayı `mvn spring-boot:run` ile çalıştırır ve çalıştırılabilir jar üretir.

JPA ve PostgreSQL bağımlılıklarını **bilerek eklemedik.** Veritabanı ayarı olmadan JPA'lı bir Spring Boot uygulaması açılışta hata verir. Bunları Aşama 3'te ekleyeceğiz.

## Spring Boot başlangıç yapısı

- **`ItOpsManagerApplication.java`:** `@SpringBootApplication` ile uygulamanın giriş noktası. `main` metodu Spring'i başlatır, gömülü Tomcat'i ayağa kaldırır. Bu sınıf diğer paketlerin üst paketinde (`com.itops.manager`) durur; Spring alt paketleri otomatik tarar.
- **`application.properties`:** Uygulama adı ve port (8080).
- **`ItOpsManagerApplicationTests.java`:** Uygulama bağlamının hatasız yüklendiğini kontrol eden tek test.

## Sonraki adım

Aşama 2: ihtiyaç analizi, tablolar, ER diyagramı ve PostgreSQL şema dosyaları.

---

# Bilgi Notu: Aşama 2 (Veritabanı Tasarımı, v4 - vize veritabanı tamam)

**Durum:** Veritabanı tasarımı tamamlandı (22 tablo), PostgreSQL 16'da kuruldu ve test edildi; kullanıcı onayı bekliyor. Henüz Entity, Repository, Service, Controller, JWT, Spring Security veya React kodu yoktur (final).

## Dosyalar

| Dosya | Görevi |
|---|---|
| `database/01_schema.sql` | 22 tablo, PK/FK/UNIQUE/CHECK/NOT NULL |
| `database/02_indexes.sql` | 3 partial unique index (bütünlük); performans indexleri bilerek ertelendi |
| `database/03_views.sql` | 9 view |
| `database/04_functions.sql` | 6 saklı fonksiyon |
| `database/05_triggers.sql` | Durum senkronu, geçmiş, geçiş kuralları, append-only, silme yasağı, bildirim |
| `database/06_sample_data.sql` | Örnek veri (10 çalışan, 15 cihaz, 6 talep, 7 bakım vb.) |
| `database/99_drop_all.sql` | Yalnızca geliştirme |
| `database/tests/vize_db_tests.sql` | 237 otomatik test |
| `database/tests/explain_analyze_demo.sql` | Index öncesi/sonrası ölçüm |
| `docs/er_diyagrami.png` | ER diyagramı görseli |

Kurulum sırası: 01, 02, 03, 04, 05, 06 (boş veritabanında).

## v3'ten farklar

- 8 tablo -> 22 tablo. Yeni: users, suppliers, purchases, 4 teknik özellik tablosu, asset_location_history, ticket_comments, fault_records, maintenance_status_history, warranty_service_records, notifications, audit_logs.
- **Cihaz durumu:** `ACTIVE/RETIRED` türetmesi yerine saklanan `AVAILABLE/ASSIGNED/IN_MAINTENANCE/FAULTY/RETIRED` (kullanıcı kararı); trigger ile senkron, değişmezler COMMIT'te doğrulanır.
- **Rol:** ayrı `roles` tablosu yok; `users.role` CHECK (`ADMIN/IT_STAFF/EMPLOYEE`). `employees.is_it_staff` kaldırıldı.
- **Trigger zamanlaması:** Aşama 6'dan öne alındı (vize = veritabanı tamam). K1, K2, IT personeli, M2 artık veritabanında korunuyor.
- Tüm FK `ON DELETE RESTRICT`; ana kayıtlar silinemez; geçmiş/audit tabloları değiştirilemez.
- Bakım türü REPAIR/UPGRADE -> `CORRECTIVE`; `ticket_status_history.note` ve `assets.purchase_date` kaldırıldı.

## Test sonucu (gerçek çalıştırma)

- 237 testin 237'si geçti (PostgreSQL 16.15); `99_drop_all.sql` sonrası yeniden kurulumda da 237/237.
- Kasıtlı bozulmuş kopyada (3 koruma kaldırıldı) 22 test düştü: testler gerçekten hata yakalıyor.
- Eşzamanlılık: iki oturumda aynı cihaz aynı anda zimmetlenince ikincisi reddedildi (elle denendi).
- EXPLAIN ANALYZE (300.000 talep): `requester_id` sorgusu 12,5 ms -> 0,17 ms; açık+kritik partial index 20,1 ms -> 1,07 ms.
- Katalog: 22 tablo, 214 sütun, 9 view, 162 kısıt (22 PK, 45 FK, 13 UNIQUE, 82 CHECK), 38 index, 28 fonksiyon, 37 trigger + 3 constraint trigger.
- **Doğrulanmadı:** Spring/JPA eşlemesi ve Maven derlemesi (bu ortamda Maven Central yok).

## Onay bekleyen karar

Talep ve bakım yalnızca aktif `IT_STAFF`'a atanabilir; ADMIN'e atama reddedilir. Admin de atanabilsin isteniyorsa tek satırlık değişiklik. Diğer açık noktalar: `VERITABANI_TASARIMI.md` bölüm 10.

## Sonraki adım

Onay sonrası Aşama 3: PostgreSQL kurulumu, pgAdmin, Spring bağlantısı, Entity'ler (şema `validate` ile doğrulanır).

---

# Bilgi Notu: Çalışan ve Departman Modülü (2026-11-15)

Ayrıntı ve örnek istekler: `docs/EMPLOYEE_AND_DEPARTMENT.md`.

## Ne eklendi?

- `departments` ve `employees` için Repository, Service, Controller ve DTO katmanları. Listeleme, tek kayıt, oluşturma, güncelleme ve aktif/pasif yapma işlemleri var, **fiziksel silme yok**.
- Endpoint'ler: `/api/v1/departments` ve `/api/v1/employees`. Aktiflik `PATCH .../{id}/status` ile `{"active": false}` gönderilerek değişir.
- Yetki: yazma yalnızca ADMIN. IT_STAFF her şeyi okur. EMPLOYEE yalnızca kendi çalışan kaydını ve departman listesini görür.

## Öğrenilecek 4 fikir

1. **Satır bazlı yetki:** URL kuralı "EMPLOYEE `/employees/{id}`'ye girebilir" der. Hangi `id`'yi görebileceğine ise Service karar verir: yalnızca token'daki kullanıcının kendi kaydı.
2. **Ön kontrol + DB son savunma hattı:** Service, e-posta tekilliğini ve zimmeti önceden kontrol edip anlamlı bir mesaj döner. İki istek aynı anda gelirse DB yakalar ve `DatabaseErrorMapper` hatayı aynı mesaja çevirir.
3. **Kuralı iki yerde yazmamak:** "Pasife alınan çalışanın hesabı DISABLED olur" kuralını yalnızca DB trigger'ı uygular. Java bunu tekrar yazmaz, yalnızca `flush()` ile trigger'ın hemen çalışmasını sağlar.
4. **Tek güncelleme mantığı:** `PUT /users/{id}` ve `PUT /employees/{id}` aynı alanları `EmployeeService.applyProfile` ile günceller.

## Test sonucu (gerçek çalıştırma)

`mvn -o clean test` → `Tests run: 102, Failures: 0, Errors: 0, Skipped: 0`. Yeni testler 41 tane: 19 Mockito, 2 birim, 10 `@WebMvcTest`, 10 entegrasyon. Entegrasyon testleri yalnızca `iots_manager_test` üzerinde çalıştı ve `@Transactional` ile geri alındı. Çalıştırmadan sonra tabloda kalan satır sayısı 0.
