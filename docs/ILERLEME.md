# İlerleme Takibi (2026-11-16 oturumu)

Bu dosya uzun çalışma oturumunun kaldığı yeri gösterir. Oturum yarıda kesilirse buradan devam edilir.
Durum: ✅ doğrulandı (test + curl), 🔶 kod var / kısmen doğrulandı, ⬜ başlanmadı.

## Fazlar

| Faz | Kapsam | Durum | Not |
|---|---|---|---|
| 0 | Hazırlık: şema/kod incelemesi, bu dosya, `mvn test` | ✅ | 127/127 test geçti (bkz. Faz 0 notu) |
| 1 | Cihaz modülü (kategori, cihaz, teknik özellik, konum, tedarikçi, satın alma) + frontend | ✅ | Bkz. Faz 1 notu |
| 2 | Zimmet (zimmet/iade/devir/onay) + frontend | ✅ | Bkz. Faz 2 notu |
| 3 | Destek talebi + frontend | ✅ | Bkz. Faz 3 notu |
| 4 | Dashboard ve raporlar | ✅ | Bkz. Faz 4 notu |
| 5 | Bakım, arıza, garanti | ✅ | Bkz. Faz 5 notu |
| 6 | Bildirim ve audit log | ✅ | Bkz. Faz 6 notu |
| 7 | Cilalama, rol senaryoları, dokümanlar | ✅ | Bkz. Faz 7 notu |

## Faz 0 notu

- Önceki oturumdan: Asset modülü (entity, service, controller, 25 test) yazılmıştı; Assignment hiç yoktu.
- `mvn -o clean test`: Tests run 127, Failures 0, Errors 0 (AssetIntegrationTest 5/5 `iots_manager_test`'te).
- `iots_manager` içeriği: 9 kullanıcı, 10 çalışan, 15 cihaz, 9 zimmet, 6 talep, 7 bakım, 5 arıza, 35 bildirim.
- Ortamda yalnızca `ADMIN_PW` (ahmet.yilmaz, ADMIN) var. IT_STAFF/EMPLOYEE parolaları bilinmiyor:
  rol senaryoları entegrasyon testleriyle ve `iots_manager_test`'e bağlı ayrı backend örneğiyle denenecek.

## Faz 1 notu (Cihaz modülü)

- Backend: `AssetService` (liste sayfalı/aramalı, detay, oluştur/güncelle + teknik özellik aynı transaction'da,
  `PUT /assets/{id}/specs`, elle durum, konum), `CatalogService` (kategori, tedarikçi, satın alma),
  `AssetQueryRepository`, `AssetSpecRepository` (INET/MACADDR upsert), `CatalogQueryRepository`, `SqlPaging`.
- Yetki: konum ekleme yalnızca ADMIN (SecurityConfig + Service); kategori yazma ADMIN+IT; tedarikçi/satın alma
  yazma yalnızca ADMIN, okuma ADMIN+IT; EMPLOYEE yalnızca kendi zimmetli cihazı (fiyat/maliyet/satın alma gizli).
- Test: `mvn test` Asset* 32 + `InventoryIntegrationTest` 6 geçti (iots_manager_test).
- curl (çalışan backend, iots_manager): liste/sayfa/arama, detay (specs, konum, tedarikçi, `fn_asset_total_maintenance_cost`),
  kategoriler, tedarikçiler, satın almalar, cihaz oluşturma (201), tekrar etiket (409), doğrulama (400),
  ASSIGNED elle (400), konum ekleme (201, audit UPDATE), yanlış tür spec (400).
- Frontend: tasarım kiti (`components/ui/kit.jsx`: DataGrid, Drawer, Modal, ConfirmDialog, Toast, Tabs, Timeline...),
  gruplu rol bazlı menü (yalnızca hazır sayfalar), üst çubuk genel arama, breadcrumb; Cihazlar (filtre + detay çekmecesi),
  Kategoriler, Satın alma (tedarikçi + fatura). `npm run build` geçti; headless Chrome ile 4 sayfa açıldı, konsol hatası yok.

## Faz 2 notu (Zimmet)

- Backend: `AssignmentService` + `AssignmentQueryRepository`. Yazma yalnızca `fn_assign_asset`, `fn_return_asset`,
  `fn_transfer_asset` ile; kurallar trigger'da (Java'da tekrar yok). Aktif liste `v_active_assignments` üzerinden.
  Teslim onayı: yalnızca zimmetin sahibi, idempotent. İade `markFaulty=true` ise aynı transaction'da cihaz FAULTY
  (ayrı `STATUS_CHANGE` audit). Audit: ASSIGN, RETURN, devirde ASSIGN (`type=TRANSFER`), onayda UPDATE.
- Endpoint'ler: `GET/POST /assignments`, `/assignments/my`, `/assignments/{id}`, `/{id}/return`, `/{id}/transfer`,
  `/{id}/acknowledge`, `/assets/{id}/assignments`, `/employees/{id}/assignments`.
- Test: `AssignmentIntegrationTest` 9/9 (çift zimmet, iade sonrası AVAILABLE, hasar açıklaması, devir, onay yetkisi,
  pasif çalışan, ortak cihaz, 404). curl (COMMIT dahil, gerçek DB): DEMO-0001 zimmet 201 → çift zimmet 409 →
  ADMIN başkasının zimmetini onaylayamaz 403 → DAMAGED açıklamasız 400 → iade 200, cihaz AVAILABLE; audit ASSIGN/RETURN.
- Frontend: Zimmetler sayfası (aktif/geçmiş/tümü), 3 adımlı zimmet sihirbazı, iade (arızalı işaretleme seçeneği),
  devir; cihaz çekmecesinde zimmet geçmişi; EMPLOYEE için Zimmetlerim (Teslim aldım) ve Cihazlarım. Build geçti.

## Faz 3 notu (Destek talebi)

- Backend: `SupportTicket`/`TicketComment` entity, `TicketService`, `TicketQueryRepository` (liste/filtre/sayfa,
  yorum, durum geçmişi, `fn_ticket_resolution_time`, `v_it_staff_workload`). Geçişler, yeniden açmama, IT_STAFF
  ataması, `resolved_at`, durum geçmişi ve bildirimler trigger'da. Service: EMPLOYEE yalnızca kendi talebi
  (liste filtresi zorla kendisi), öncelik gönderirse 403, yalnızca kendine zimmetli cihazı bağlar; RESOLVED/CLOSED
  açıklama zorunlu (RESOLVED→CLOSED'da yeni kapanış notu, eski notun sonuna eklenir); IT_STAFF atanmamış talebi
  işleme alınca kendine atanır; kapalı talebe yorum yok. Audit: CREATE, UPDATE (sınıflandırma/atama), STATUS_CHANGE.
- Test: `TicketIntegrationTest` 6/6. Not: testte tek transaction olduğundan `now()` sabit; aynı duruma iki kez
  geçişte bildirim dedup_key'i çakışıyor (gerçek kullanımda olmaz) — test bu gerekçeyle 4 bildirim bekler.
- curl (gerçek DB): talep #7 "[DEMO] curl testi" açıldı → ADMIN'e atama 400 → IT_STAFF'a atama → IN_PROGRESS →
  açıklamasız RESOLVED 400 → RESOLVED → yorum → CLOSED → yeniden açma 409. Geçmiş 4 satır (trigger).
- Frontend: Talepler (sekmeler: bana atanan/açık/atanmamış/tümü, filtreler), talep çekmecesi (durum düğmeleri,
  atama, öncelik/kategori, yorumlar, durum zaman çizelgesi, çözüm süresi), Yeni talep (EMPLOYEE'de öncelik alanı yok,
  yalnızca kendi cihazları). EMPLOYEE için aynı sayfa "Taleplerim".

## Faz 4 notu (Dashboard ve raporlar)

- Backend: `ReportService` + `ReportQueryRepository` (salt-okunur; satırlar camelCase Map). Kullanılan view'lar:
  v_active_assignments, v_open_tickets, v_warranty_status, v_department_asset_distribution, v_maintenance_schedule,
  v_maintenance_due_by_interval, v_it_staff_workload, v_repeated_faults. Fonksiyonlar: fn_ticket_resolution_time
  (kategori ortalaması), fn_asset_total_maintenance_cost (maliyet). Ek: 6 aylık talep trendi (CTE + generate_series).
- Yetki: `/reports/me` herkes; `/reports/costs` ve `/recent-activity` yalnızca ADMIN (kurumsal maliyet/denetim);
  diğer raporlar ADMIN + IT_STAFF; EMPLOYEE kurumsal rapora 403.
- Test: `ReportIntegrationTest` 2/2 (view'lar gerçek DB'de çalışıyor + rol matrisi). curl: overview/costs/tickets/
  recent-activity gerçek veriyle doğru (ör. 15 cihaz, 3 açık talep, 1 tekrarlayan arıza, 6 aylık trend).
- Frontend: 3 ayrı dashboard (ADMIN: kurumsal özet + departman dağılımı + son hareketler; IT_STAFF: bana atanan
  talepler, bakımlarım, tekrarlayan arızalar; EMPLOYEE: cihazlarım, açık taleplerim, teslim onayı uyarısı), Raporlar
  sayfası (envanter/garanti, talep, bakım/arıza, maliyet [yalnızca ADMIN]). Grafikler dataviz yönergesine göre
  (tek eksen, sabit kategorik renk sırası, durum renkleri etiketli). Ekran görüntüsüyle kontrol edildi.

## Faz 5 notu (Bakım, arıza, garanti)

- Backend: `MaintenanceRecord`, `FaultRecord`, `WarrantyServiceRecord` entity; `MaintenanceService`,
  `MaintenanceQueryRepository`, `MaintenanceController` (`/maintenance` + from/to takvim filtresi, `/faults`,
  `/warranty-services`); hepsi ADMIN + IT_STAFF. Geçişler, IT_STAFF ataması, cihaz IN_MAINTENANCE senkronu,
  tarihler, durum geçmişi, garanti kapsamı kontrolü trigger'da. Service: arıza kapanışında `resolved_at` ve sonuç
  notu (trigger yok), kapanmış arıza ve sonuçlanmış servis kaydı değişmez (yalnızca Service kuralı).
- Sorun/çözüm: `@Generated(writable=true)` + `@DynamicUpdate` Hibernate'te eksik parametreli UPDATE üretti
  (SQLState 22023). Trigger'ın doldurduğu `started_date`/`completed_date` entity'de salt-okunur yapıldı.
- Test: `MaintenanceIntegrationTest` 6/6 (bakım→cihaz IN_MAINTENANCE→ASSIGNED'a dönüş, maliyet `fn_asset_total_maintenance_cost`,
  geçersiz geçiş 409, ADMIN atanamaz 400, arıza sonuç zorunlu ve kapanınca değişmez, talep-cihaz bileşik FK 400,
  garanti dışı tarih 400). curl: açık bakımlar, Kasım takvimi, arızalar, servis kayıtları, PLANNED→COMPLETED 409.
- Frontend: Bakım (liste + aylık takvim + çekmece: durum düğmeleri, ayrıntı düzenleme, geçmiş), Arızalar, Garanti
  (durum listesi + servis kayıtları, sonuçlandırma), cihaz çekmecesinde "Bakım ve arıza" sekmesi.

## Faz 6 notu (Bildirim ve audit log)

- Backend: `NotificationService` + `NotificationQueryRepository` + `NotificationController`.
  `/notifications` (kendi bildirimleri; okunmamış/önem/tür filtresi, sayfalı), `/unread-count`, `/{id}/read`
  (başkasınınki 404), `/read-all`, `POST /notifications/generate` (yalnızca ADMIN, `fn_generate_due_notifications`,
  idempotent). `@Scheduled` günlük üretim (`app.notifications.cron`, varsayılan 07:00; `SchedulingConfig`,
  testte `app.scheduling.enabled=false`). `/audit-logs` (yalnızca ADMIN; kullanıcı/işlem/tablo/kayıt/tarih filtresi).
- Yeni audit yazımları: kullanıcı oluşturma (CREATE), rol değişikliği (ROLE_CHANGE), hesap durumu (STATUS_CHANGE),
  giriş başarılı/başarısız (LOGIN_SUCCESS / LOGIN_FAILED; neden kodu, parola asla yazılmaz). `login()`
  `noRollbackFor=LoginFailedException` olduğu için başarısız giriş kaydı kalıcıdır.
- `DatabaseErrorMapperTest` beklentisi yeni SQLState eşlemesine göre güncellendi (DB metni yine sızmıyor).
- Test: `NotificationAuditIntegrationTest` 3/3; tüm paket `mvn -o clean test`: **Tests run: 166, Failures: 0, Errors: 0**.
- curl: 5 okunmamış, liste, elle üretim iki kez `created: 0` (idempotent), audit listesi ve LOGIN_SUCCESS kaydı.
- Frontend: üst çubukta bildirim zili (okunmamış rozeti, açılır liste, tümünü okundu, 60 sn'de yenileme),
  Bildirimler sayfası (ADMIN için "şimdi üret"), Denetim kayıtları (filtreler + önceki/yeni değer JSON çekmecesi).

## Faz 7 notu (Cilalama, rol senaryoları, teslim)

- Frontend: Kullanıcılar (yeni: hesap açma, rol değiştirme, onay/ret, devre dışı/aktif, onay bekleyen sekmesi),
  Çalışanlar (oluştur/düzenle, pasif/aktif, detay çekmecesinde zimmet geçmişi), Departmanlar (oluştur/düzenle,
  pasif/aktif) yeni arayüz standardında. Bu üç uç tam liste döndüğü için arama/sayfalama istemci tarafında.
  Eski `DepartmentsPage.jsx`, `EmployeesPage.jsx`, `DataTable.jsx` kaldırıldı. `vite.config.js`: `API_TARGET` ile proxy hedefi.
- **Rol senaryoları ve uçtan uca senaryo** (`iots_manager_test`'e bağlı ayrı backend, port 8081; gerçek HTTP, COMMIT'li):
  **43/43 kontrol geçti.** Kapsanan zorunlu senaryolar: pasif kullanıcı giremez (401), çift zimmet engeli (409),
  iade sonrası AVAILABLE, çalışan başkasının cihazını/zimmet geçmişini/talebini göremez (403), çalışan kurumsal
  rapora/maliyete/denetim kaydına giremez (403), IT_STAFF maliyet raporuna giremez, yetkisiz konum değişikliği (IT ve
  çalışan 403, ADMIN 201), yarıda kalan devir (pasif çalışana) tamamen geri alınır (eski zimmet aktif, cihaz ASSIGNED),
  talep kapatmada açıklama zorunlu (400), geçmişli cihaz silinemez (API'de uç yok; DB DELETE trigger hatası),
  audit log değiştirilemez (DB UPDATE trigger hatası), çalışan öncelik belirleyemez (403).
  Uçtan uca: ADMIN cihaz ekler (teknik özellikli) → zimmetler → çalışan teslim onayı → çalışan talep açar →
  IT_STAFF önceliklendirir, işleme alır, yorum yazar, çözer, açıklamasız kapatma 400, açıklamayla kapatır
  (geçmiş OPEN>IN_PROGRESS>RESOLVED>CLOSED) → iade → cihaz AVAILABLE → çalışana bildirimler → audit ASSIGN/UPDATE/RETURN.
  Betik oturum çalışma alanındaydı (`scenarios.sh`); parola çalışma anında rastgele üretildi, hiçbir yere yazılmadı.
- Test DB'de kalıcı senaryo verisi kaldı: `rol.*@itops.local` çalışanları (hepsi PASİF, aktif hesap 0), "Rol Senaryo"
  departmanı, "Rol Dizustu" kategorisi, `ROL-*` cihazlar, 1 talep ve audit kayıtları (silinemez). Bu yüzden
  `IntegrationTestBase.auditCount` yalnızca testin kendi transaction'ındaki satırları sayacak şekilde düzeltildi
  (`created_at = now()`); sonrasında tüm paket yine **166/166** geçti.
- EMPLOYEE arayüzü canlı denendi (test DB, geçici 5174 frontend): dashboard (teslim onayı uyarısı), Zimmetlerim
  ("Teslim aldım"), Taleplerim; `/assets` adresi çalışanı ana sayfaya yönlendirir. Konsol hatası yok.
- Dokümanlar: `docs/BACKEND_MODULLERI.md` (tüm endpoint'ler, rol matrisi, örnek istek/cevap), README çalıştırma adımları.

## Son kontrol (2026-11-16)

- `mvn -o clean test`: **Tests run: 166, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS.**
- `npm run build`: uyarısız geçti.
- Çalışan sunucular: backend `localhost:8080` (iots_manager), frontend `localhost:5173`.

## Mimari kararlar (bu oturum)

1. **Yazma**: JPA entity (FK'ler düz `Integer` alan, ilişki nesnesi yok) veya DB fonksiyonu (`fn_assign_asset` vb.).
   **Okuma/listeler**: `*QueryRepository` sınıfları `NamedParameterJdbcTemplate` ile JOIN/view sorgusu yapıp
   doğrudan DTO döndürür. Sebep: sayfalama + arama + çok tablolu JOIN tek SQL'de, N+1 yok, view'lar doğrudan kullanılır.
   Katman sırası korunur: Controller → Service → Repository → DB.
2. **Sayfalama**: `?page=0&size=20&sort=alan,asc|desc` (Spring `Pageable`). Sıralama alanları her sorguda
   beyaz listeyle SQL sütununa çevrilir (SQL enjeksiyonu yok). Cevap: `PageResponse {content, page, size, totalElements, totalPages}`.
3. **Aktör alanları** (`assigned_by_id`, `changed_by_id`, `updated_by_id`, `created_by_id`) çalışan id'sidir;
   `AuthenticatedUser.employeeId` her istekte DB'den doldurulur. Audit log `actor_user_id` kullanıcı id'sidir.
4. **DB hata çevirisi**: `DatabaseErrorMapper` önce kısıt/fonksiyon adı/mesaj parçası, sonra SQLState
   (23505 → 409, 23503 → 409, 23514 → 400/409, 23001 → 409, P0001 → 409) ile Türkçe mesaj üretir.
   COMMIT anında patlayan ertelenmiş trigger (`TransactionSystemException`) da aynı yoldan çevrilir.
5. **Audit action eşlemesi** (CHECK listesi sabit, şema değişmez): konum değişikliği → `UPDATE`
   (`entity_type=asset_location_history`), devir → `ASSIGN` (`new_values.type=TRANSFER`), teslim onayı → `UPDATE`,
   talep/bakım/arıza durum değişikliği → `STATUS_CHANGE`, talep atama → `UPDATE`.

## Açık sorunlar / varsayımlar

- **Gerçek DB'de demo kayıt (benim hatam):** curl testinde `DEMO-0001` (Lenovo ThinkPad T14, asset_id 16)
  `iots_manager`'a yanlış kategoriyle ("Masaüstü Bilgisayar") eklendi; teknik özelliği LAPTOP. Kategori tasarım gereği
  değiştirilemez, cihaz silinemez. Düzeltme kullanıcı kararı: ya böyle kalır ya da cihaz `RETIRED` yapılır.
- Kategori/tedarikçi adı tekilliği büyük/küçük harfe duyarlı (DB UNIQUE ile aynı; departman kararıyla tutarlı).
- Kategori yazma yetkisi ADMIN + IT_STAFF (cihaz yönetiminin parçası sayıldı); tedarikçi/satın alma yazma yalnızca ADMIN.
- Emekli cihazın konumu değiştirilemez (yalnızca Service kuralı).
- **Gerçek DB'ye curl testleriyle yazılan kayıtlar** (normal işleyiş; silinemezler): DEMO-0001 cihazı + konumu,
  1 zimmet/iade (Hasan Koç, assignment 10), talep #7 "[DEMO] curl testi" (kapalı), elle bildirim üretimi (0 yeni),
  ilgili audit kayıtları ve ADMIN giriş kayıtları.
- Kullanıcı/çalışan/departman uçları sayfalama yapmıyor (önceki oturumdan); arayüzde istemci tarafı sayfalama var.
- Raporlarda satırlar `Map` (camelCase) olarak dönüyor; tip güvenli DTO'ya çevrilmedi (salt okunur rapor).
- Talep durum geçişinde aynı transaction içinde aynı duruma ikinci kez geçilirse bildirim dedup_key'i çakışır
  (yalnızca testte görülür; gerçek kullanımda her istek ayrı transaction).
- Arıza kaydı cihazı otomatik FAULTY yapmaz (önceki karar korunur); arayüz bunu ayrıca hatırlatır.
- Bildirim zili 60 sn'de bir okunmamış sayısını sorar (WebSocket yok, kapsam dışı).
- Mobil (390 px) dashboard, cihaz listesi ve talep çekmecesi ekran görüntüsüyle kontrol edildi: tablolar kart içinde
  yatay kayar, sayfa taşmaz. Tüm sayfalar tek tek mobilde denenmedi.
- Doğrulanmayanlar: backup/restore denenmedi; uygulama DB rolü (audit için yalnızca INSERT/SELECT) oluşturulmadı;
  parola sıfırlama ve ADMIN'in kilit açması yok (önceki oturumdan).

---

# 2026-11-17 turu: veri, görünüm, kod okunabilirliği, farklılaştırıcı özellikler

Kullanıcının kararları (4 soru turu): orta veri, 12 aya yayılmış Türkçe içerik; açık+koyu tema, indigo,
dengeli yoğunluk; orta düzey Türkçe yorum, `KOD_REHBERI.md`, `SUNUM_NOTLARI.md`; özellikler: risk skoru,
departman maliyet analizi, bakım takvimi + gecikme, cihaz yaşam döngüsü, yazdırılabilir zimmet formu.
Seçilmeyenler: Ctrl+K arama, Kanban, etkinlik akışı, sistem sağlığı, CSV dışa/içe aktarma, QR etiket.
Çalışma biçimi: faz faz, her fazda durup göster.

## Faz 1: demo verisi (`database/07_demo_data.sql`) ✅ 2026-11-17

- Tek transaction, yalnızca ekleme, tekrar çalıştırılabilir (`@demo.itops.local` çalışanları varsa hiçbir şey eklemez).
  Trigger'lar kapatılmadı; olaylar tarih sırasıyla, uygulamanın kullandığı SQL ile üretildi.
- Geçmiş tarihli iade: `fn_return_asset` ile aynı UPDATE, `returned_at` geçmiş tarih. Değişmezler (I1-I5)
  betik sonunda `SET CONSTRAINTS ALL IMMEDIATE` ile denetlendi.
- Bildirimler: betiğin ürettiği 831 bildirim olay tarihine çekildi; 3 günden eskiler okundu yapıldı.
  Betik öncesi bildirimlere dokunulmadı. `audit_logs`'a yazılmadı (sahte denetim geçmişi olmasın).
- Demo hesapların parolası: `PasswordHashTool` ile üretilen özet `-v demo_hash=` ile verildi; dosyada yok.
- Deneme: `iots_manager_test` üzerinde 06 + 07 + kontroller tek transaction, ROLLBACK (iki kez; ikinci çalıştırma 0 satır).
- Yükleme (`iots_manager`, COMMIT): +50 çalışan/hesap, +134 cihaz, +206 zimmet, +151 talep (634 durum geçmişi,
  230 yorum), +79 arıza, +93 bakım (254 durum geçmişi), +14 garanti servis, +231 konum, +13 satın alma, +5 departman,
  +3 tedarikçi, +1 kategori (Projeksiyon Cihazı), +831 bildirim.
- Yükleme sonrası kontroller (salt okunur, gerçek DB): değişmez ihlali 0, gelecek tarihli kayıt 0, ters sıralı
  durum geçmişi 0, çakışan zimmet 0, işe girişten önce zimmet 0; betik öncesi 16 cihazın durumları aynı.
- Sonuç: 150 cihaz (62 zimmetli, 59 boşta, 9 arızalı, 7 bakımda, 13 emekli), 158 talep (20 açık + 5 çözüldü),
  her ay 4-20 talep; 7 geciken, 12 yaklaşan bakım; 15 cihazın garantisi 60 gün içinde bitiyor; 10 tekrarlayan arızalı cihaz.
- Ekran görüntüleri (ADMIN): `docs/ekran_goruntuleri/faz1/` (konsol hatası yok).
- Bilinen küçük kusurlar: bazı "Diğer/Yazılım" talepleri rastgele bir cihaza bağlı (ör. "E-posta grubuna ekleme"
  + PC); dashboard'daki "Garanti uyarıları" en eski bitenleri önce gösteriyor; departman grafiğinin x ekseni
  etiketleri üst üste biniyor (Faz 2'de düzeltilecek). Demo hesapların parolası yalnızca kullanıcıda;
  EMPLOYEE/IT_STAFF görünümü bu yüzden ekran görüntüsüyle denenmedi.
- Not: bu terminaldeki `JWT_SECRET` 8 bayt olduğu için backend, yalnızca bu çalıştırmaya özel rastgele 48 baytlık
  secret ile başlatıldı (hiçbir yere yazılmadı).

## Faz 2: görünüm ✅ 2026-11-17

- **Açık/koyu tema** (`src/lib/theme.js`, `components/layout/ThemeToggle.jsx`, `index.css`): Tailwind 4 renk sınıfları
  CSS değişkeninden okunduğu için `.dark` altında yalnızca değişkenlerin karşılığı yeniden tanımlandı (slate ölçeği
  ters çevrildi, brand/red/amber/emerald/sky açık tonları koyulaştırıldı). Bileşenlere tek tek `dark:` eklenmedi.
  `bg-white` yerine `bg-surface` (yeni tema rengi). Seçim `localStorage` (`itops.theme`), ilk açılışta sistem tercihi;
  `index.html` içindeki küçük betik temayı React'ten önce uygular (beyaz parlama olmaz). Grafik eksen/ızgara renkleri
  de değişkenlere bağlandı. Düğme üst çubukta ve giriş ekranında.
- **Cihaz detay sayfası** `/assets/:assetId` (`pages/AssetDetailPage.jsx`): özet kartları (konum, garanti, alış fiyatı,
  bakım/servis maliyeti), işlem düğmeleri, sekmeler. Çekmece ile ortak kod `components/assets/AssetDetail.jsx`
  (`useAssetDetail`, `AssetActions`, `AssetTabs`); çekmece zimmet ekranlarında hızlı bakış olarak kaldı, "Tam sayfa"
  bağlantısı eklendi. Listeden tıklayınca sayfa açılır; eski `/assets?id=` bağlantıları yönlendirilir.
- **Cihaz listesi:** durum çipleri (sayılarıyla, tıklanınca süzer). **Talepler:** sekmelerde açık/atanmamış sayısı,
  açılış sütununda göreli yaş ("5 gün önce").
- **Dashboard:** departman grafiği yatay yığılmış çubuk (etiketler artık üst üste binmiyor, büyükten küçüğe,
  "Atanmamış" en sonda). Garanti uyarıları backend'de yeniden sıralandı (`ReportQueryRepository.warranty`):
  önce yaklaşanlar, sonra bitenler; ikisinde de bugüne en yakın tarih üstte (Raporlar sayfası da etkilenir).
- Doğrulama: `npm run build` geçti; `mvn -o clean test` **166/166**; headless Chrome ile açık/koyu ve 390 px mobil
  ekran görüntüleri `docs/ekran_goruntuleri/faz2/`, konsol hatası yok.
- Bilinen: Dashboard "Toplam cihaz" emeklileri saymaz (137), cihaz listesindeki "Tümü" çipi sayar (150).
  EMPLOYEE/IT_STAFF görünümleri demo parolası bende olmadığı için ekran görüntüsüyle denenmedi.

## Faz 3: kod okunabilirliği ✅ 2026-11-17 (uzun satırlar hariç)

- **Çok sayfalı dosyalar bölündü** (her sayfa kendi dosyasında, `default export`): `OrganizationPages.jsx` →
  `DepartmentsPage`, `EmployeesPage`, `UsersPage` (+ ortak yardımcılar `lib/organization.js`);
  `FaultsWarrantyPages.jsx` → `FaultsPage`, `WarrantyPage`; `NotificationsAuditPages.jsx` → `NotificationsPage`,
  `AuditLogsPage`; `MyAssignmentsPage.jsx` → `MyAssignmentsPage` + `MyAssetsPage`. Uzun JSX satırları bölündü,
  karmaşık iç içe koşullar `content` değişkenine / küçük bileşenlere (ör. `ActiveAssignmentCard`, `confirmMessage`) ayrıldı.
- **`ui/kit.jsx` (407 satır)** → `ui/fields.jsx` (form alanları), `ui/overlays.jsx` (Modal, Drawer, Confirm, Toast),
  `ui/data.jsx` (DataGrid, Tabs, Timeline…). `kit.jsx` artık yalnızca bunları dışa veren toplama dosyası; sayfa
  `import`'ları değişmedi. Kod satır satır taşındı (davranış aynı).
- **Backend:** `AssetService` (387 → 336 satır): doğrulama `AssetValidation`, audit görüntüleri `AssetSnapshots`
  sınıfına; create/update ortak alanları `applyEditableFields`, departman değişikliği `changeSharedDepartment`,
  elle durum kuralı `ensureManuallyChangeable` metotlarına ayrıldı. `MaintenanceService` (305 satır, 3 konu) →
  `MaintenanceService` + `FaultService` + `WarrantyServiceRecordService` (+ `MaintenanceSupport`);
  `MaintenanceController` üç servise bağlandı, URL'ler aynı. `DatabaseErrorMapper`'a "neden var / nasıl tanır /
  adımlar" açıklaması ve örnek hata mesajları eklendi (mantık aynı).
- **Yorumlar:** başlığı olmayan 37 frontend ve 19 Java dosyasına "bu dosya ne yapar" başlığı eklendi. Yorumlardaki
  eksik Türkçe karakterler düzeltildi (iki geçiş, yalnızca `/* */` ve `//` içinde; kod/metin/SQL'e dokunulmadı):
  ilk geçiş projenin kendi Türkçe dokümanlarından türetilen 478 kelimelik sözlükle (678 satır), ikinci geçiş elle
  eşlenen ~170 kelimeyle (197 satır). Dokümanlarda hiç geçmeyen nadir ek biçimleri ASCII kalmış olabilir.
- Doğrulama: her adımdan sonra `npm run build` geçti, `mvn -o clean test` **166/166**; bölünen 9 sayfa headless Chrome
  ile açıldı, konsol hatası yok.
- **Yapılamayan:** frontend'de 140 karakteri aşan **239 satır** kaldı (en çok `maintenance/forms.jsx`,
  `ProcurementPage`, `MaintenancePage`). Prettier ile tek seferlik biçimlendirme (npx, bağımlılık eklemeden)
  izin denetiminde reddedildi; kullanıcı kararı bekliyor.

## Faz 4: özellikler ✅ 2026-11-17/18

- (b) uzun satırlar: `maintenance/forms.jsx`, `ProcurementPage`, `MaintenancePage`, `TicketDrawer` elle düzenlendi
  (+ ortak `FormFooter`). 140+ satır 239 → ~199.
- Backend: `InsightQueryRepository` (risk skoru CTE, departman maliyeti, yaşam döngüsü UNION ALL), `InsightService`;
  uçlar `GET /reports/asset-risk` (ADMIN+IT), `GET /reports/department-costs` (yalnızca ADMIN, SecurityConfig),
  `GET /assets/{id}/timeline` (ADMIN+IT). `AssignmentItem`'a `serialNumber`, `employeeTitle`. Yeni
  `InsightIntegrationTest` (3 test: puan kural kural = 65/HIGH, rol yetkileri, yaşam döngüsü, tutanak alanları).
  `mvn -o clean test` **169/169**.
- Arayüz: `/risk` sayfası (menü: Analiz › Risk ve yenileme), cihaz detayında risk kartı + "Yaşam döngüsü" sekmesi,
  Raporlar › Maliyet'e departman maliyet analizi, Bakım sayfasına geciken bakım ve periyodik bakımı gelen cihaz
  panelleri (takvim `MaintenanceCalendar.jsx`'e ayrıldı), yazdırılabilir zimmet tutanağı `/assignments/:id/form`
  ("Tutanak" bağlantıları: Zimmetler, cihaz zimmet geçmişi, Zimmetlerim). `npm run build` geçti.
- Ekran görüntüleri `docs/ekran_goruntuleri/faz4/` (5 sayfa, konsol hatası yok) gözle incelendi. Düzeltme: risk tablosu
  dar alana sığmıyordu, Kategori/Öneri sütunları kaldırıldı (kategori cihaz satırında). Raporlar › Maliyet sekmesi
  ekran görüntüsüyle değil yalnızca API testiyle doğrulandı (görüntü aracı sekme tıklayamıyor).
- Kalan: Faz 5 (`KOD_REHBERI.md`, `SUNUM_NOTLARI.md`, CLAUDE.md son durum).

## Faz 5: dokümanlar ✅ 2026-11-18

- `docs/KOD_REHBERI.md`: proje haritası, "cihazı zimmetle" isteğinin React'ten PostgreSQL'e 14 adımlık yolculuğu,
  özellik → arayüz/backend/veritabanı dosya tablosu, "neden JPA + JdbcTemplate", terimler sözlüğü.
- `docs/SUNUM_NOTLARI.md`: 10 özellik için ne / neden / SQL tekniği / demo adımları / olası sorular, demo hesapları,
  15 dakikalık demo akışı, zorunlu test senaryoları → test dosyası eşlemesi (dosyalarda aranarak doğrulandı).
- `CLAUDE.md`: durum tablosu, bilinen kısıtlar ve "sıradaki adım" güncellendi. Tur (Faz 1-5) tamamlandı.
