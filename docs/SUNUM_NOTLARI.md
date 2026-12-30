# Sunum Notları

> **Not (30.12.2026):** Test eşlemesi eski; güncel sunum için [YDG_SUNUM.md](YDG_SUNUM.md).

Hocaya sunum için hazırlık. Her özellik için şu başlıklar var: **ne**, **neden**, **hangi SQL tekniği**, **demo adımları** ve **olası sorular**.

Sondan bir önceki bölümde 15 dakikalık örnek bir demo akışı, en sonda da zorunlu test senaryolarının listesi bulunuyor.

**Demo hesapları:**

| Rol | E-posta | Parola |
|---|---|---|
| ADMIN | `ahmet.yilmaz@itops.local` | Admin parolan |
| IT_STAFF | `deniz.kurt@demo.itops.local` | Demo parolası |
| EMPLOYEE | `arda.erdem@demo.itops.local` | Demo parolası (LT-0046 bu çalışana zimmetli) |

Demo verisi `database/07_demo_data.sql` ile yüklendi: 60 çalışan, 150 cihaz, 158 talep, son 12 aya yayılmış.

---

## 0. Projeyi tek cümleyle anlatmak

"Bir kurumun BT cihazlarını satın almadan emekliliğe kadar izleyen; zimmet, destek talebi, bakım, arıza ve garantiyi yöneten, üç rollü bir web uygulaması. Veri bütünlüğü kuralları veritabanında, yetki kuralları backend'de garanti ediliyor."

**Farkı nerede?** Sıradan bir CRUD uygulamasından farkı şu: kuralları uygulama değil **veritabanı** koruyor. Örneğin aynı cihaz iki kişiye zimmetlenemez. Bunu pgAdmin'den elle SQL yazarak bile deneseniz trigger ve index buna izin vermez.

---

## 1. Rol bazlı güvenlik (JWT + Spring Security)

- **Ne:** Üç rol var: Yönetici, BT personeli ve Çalışan. Çalışan yalnızca kendi cihazlarını, zimmetlerini ve taleplerini görür.
- **Neden:** Kurumsal veri ve maliyet bilgisi herkese açık olmamalı.
- **Nasıl:**
  - Giriş yapınca bir JWT verilir; içinde yalnızca kullanıcı id'si bulunur.
  - Her istekte kullanıcı veritabanından yeniden okunur. Bu yüzden pasifleştirilen bir hesap hemen engellenir.
  - Uç bazlı rol kuralları `SecurityConfig`'te, satır bazlı görünürlük ise Service katmanında uygulanır.
- **Demo:**
  1. Çalışan olarak giriş yap. Menüde yalnızca Cihazlarım, Zimmetlerim, Taleplerim, Bildirimler ve Profilim görünür.
  2. Adres çubuğuna `/reports` yaz. Uygulama seni ana sayfaya döndürür; API de 403 verir.
- **Olası sorular:**
  - *"Menüyü gizlemek güvenlik mi?"* Hayır. Asıl kontrol backend'de. Postman ile istek atılsa bile 403 döner; testlerde bu doğrulanıyor.
  - *"Parola nasıl saklanıyor?"* BCrypt ile. DB'deki bir CHECK kısıtı düz metin parolanın yazılmasını bile engelliyor.
  - *"Yanlış parola denenirse ne olur?"* 5 hatalı denemeden sonra hesap 15 dakika kilitlenir.

## 2. Zimmet, iade ve devir (transaction + trigger + partial unique index)

- **Ne:** Cihaz çalışana teslim edilir, sonra iade alınır ya da başka çalışana devredilir. Çalışan teslimi dijital olarak onaylar. Yazdırılabilir bir teslim tutanağı da vardır.
- **Neden:** Zimmet geçmişi kaybolmamalı ve aynı cihaz aynı anda iki kişide görünmemeli.
- **SQL tekniği:**
  - **Olay modeli:** Her teslim ve iade ayrı bir satırdır, geçmiş hiç silinmez.
  - **Çift zimmet engeli:** `returned_at IS NULL` koşulu üzerinde partial unique index.
  - **Saklı fonksiyonlar:** `fn_assign_asset`, `fn_return_asset`, `fn_transfer_asset`.
  - **Trigger:** Cihazın durumunu otomatik olarak ASSIGNED veya AVAILABLE yapar.
  - **Ertelenmiş kısıt:** COMMIT anında I1-I5 değişmezlerini denetler.
- **Demo:**
  1. ADMIN olarak Cihazlar sayfasında boşta bir dizüstü aç, örneğin LT-0005. "Zimmetle" ile bir çalışana ver; durum otomatik "Zimmetli" olur.
  2. Aynı cihazı yeniden zimmetlemeyi dene: "Cihaz zimmetlenemez: yalnızca AVAILABLE…" mesajı gelir.
  3. "Tutanak" bağlantısıyla A4 teslim tutanağını aç ve Yazdır'a bas.
  4. Çalışan olarak gir; Zimmetlerim'de "Teslim aldım" düğmesine bas.
- **Olası sorular:**
  - *"Devir yarıda kesilirse ne olur?"* Devir iki adımdır: iade ve yeni zimmet. İkisi tek transaction içinde çalışır; ikinci adım hata verirse ilki de geri alınır, cihaz arada kalmaz.
  - *"Hasarlı iadede cihaz neden Arızalı olmuyor?"* Proje kararı: iade sonrası cihaz AVAILABLE olur. Arızalı işaretlemek ayrı ve bilinçli bir işlemdir. Hasar ise fiziksel durum (DAMAGED) ve açıklamasıyla kaydedilir.
  - *"Dijital onay e-imza mı?"* Hayır; tutanakta da yazıyor. Islak imzalı nüsha kurum arşivinde saklanır.

## 3. Destek talepleri (durum geçmişi trigger'ı)

- **Ne:** Talep açılır, BT personeline atanır, durumu OPEN → IN_PROGRESS → WAITING → RESOLVED → CLOSED olarak ilerler. Yorum eklenebilir.
- **Neden:** Kim, ne zaman, ne yaptı izlenebilsin; kapatılırken çözüm notu kaybolmasın.
- **SQL tekniği:**
  - Durum geçişlerini `fn_tickets_guard` trigger'ı denetler. Talep yeniden açılamaz.
  - Durum geçmişini `fn_tickets_history` trigger'ı otomatik yazar.
  - Kapatma notu zorunluluğu CHECK kısıtıyla korunur.
  - Açık talepler `v_open_tickets` view'ından gelir.
  - Çözüm süresi `fn_ticket_resolution_time` fonksiyonuyla hesaplanır.
- **Demo:**
  1. Talepler sayfasında "Açık talepler 20" sekmesinden bir talep aç.
  2. "İşleme al", sonra "Çözüldü" de. Açıklama boşsa kaydedilemez.
  3. Sağ panelde durum geçmişini göster.
- **Olası soru:** *"Çalışan önceliği neden seçemiyor?"* Gereksinim böyle: çalışan her talebini "kritik" işaretleyebilirdi. Öncelik alanı formda gösterilmiyor; API'ye gönderilse bile backend 403 döner.

## 4. Bakım takvimi ve gecikme uyarıları

- **Ne:**
  - Önleyici ve düzeltici bakım planlanır.
  - Bakım sayfasında liste ve aylık takvim görünümü vardır.
  - Üstte iki uyarı paneli bulunur: geciken bakımlar ve periyodik bakımı gelen cihazlar.
- **SQL tekniği:**
  - Planlanan ve devam eden bakımlar `v_maintenance_schedule` view'ından gelir (`is_overdue` alanıyla).
  - Periyodik bakımı gelen cihazlar `v_maintenance_due_by_interval` view'ından gelir. Bu view, kategorinin bakım aralığına göre bir sonraki bakım tarihini CTE ile hesaplar.
  - Bakım açılınca cihaz trigger ile "Bakımda" olur, bitince eski durumuna döner.
- **Demo:**
  1. Bakım sayfasında "Geciken bakımlar (7)" panelini göster.
  2. Periyodik bakım panelinde "Planla"ya bas; pencere o cihaz için açılır.
  3. "Takvim" görünümüne geç; geciken bakımlar kırmızı görünür.
- **Olası soru:** *"Gecikmeyi kim fark ediyor?"* Her sabah 07:00'de Spring'in zamanlanmış görevi `fn_generate_due_notifications`'ı çağırır ve BT personeline kritik bildirim gönderir. Aynı bildirim ikinci kez üretilmez (`dedup_key`).

## 5. Cihaz sağlık / risk skoru ve yenileme önerisi (CTE)

- **Ne:** Her cihaza 0-100 arası bir puan verilir. 60 ve üstü "Yenileme önerilir", 35-59 arası "İzlenmeli" sayılır.
- **Neden:** Yönetici bütçe ayırırken önce hangi cihazı yenilemesi gerektiğini görebilsin.
- **Kurallar (açıklanabilir, makine öğrenmesi yok):**

  | Kural | Puan |
  |---|---|
  | Yaş | 2 yıl 8, 3 yıl 15, 4 yıl 22, 5+ yıl 30 |
  | Son 12 ayda arıza | Arıza başına 10, en fazla 30 |
  | Garanti | Bilgi yok 10, 60 gün içinde bitiyor 8, bitmiş 15 |
  | Tarihi geçmiş planlı bakım | 10 |
  | Bakım maliyeti / alış fiyatı | %25 ve üstü 8, %50 ve üstü 15 |

- **SQL tekniği:** `InsightQueryRepository.riskScores` içinde beş adımlı bir CTE zinciri: `base → recent_faults → overdue → facts → points → scored`. Her kural ayrı bir sütunda puan üretir, bu yüzden "neden 61 puan?" sorusu kural kural cevaplanabilir.
- **Demo:**
  1. Menüde Risk ve yenileme sayfasını aç: 6 cihaz yenileme önerisi alıyor.
  2. Bir satıra tıkla; sağda puanın kural kural dökümü görünür.
  3. Cihaz detayına geç (ör. LT-0046); sağdaki risk kartı da aynı dökümü gösterir.
- **Olası soru:** *"Puanlar keyfi değil mi?"* Kurallar sabit ve sayfada yazılı. Amaç tahmin yapmak değil, şeffaf bir önceliklendirme sunmak. Eşikler tek bir sabitten (`HIGH_RISK`, `MEDIUM_RISK`) değiştirilebilir. Puanların doğruluğu, bilinen bir senaryoyla `InsightIntegrationTest`'te sınanıyor (30 + 10 + 10 + 15 = 65).

## 6. Departman maliyet analizi (FUNCTION + GROUP BY)

- **Ne:** Her departman için toplam bakım ve servis maliyeti, cihaz başına ortalama maliyet ve cihaz değerine oranı. Yalnızca Yönetici görebilir.
- **SQL tekniği:**
  - Cihaz başına maliyeti `fn_asset_total_maintenance_cost` fonksiyonu hesaplar: garanti dışı bakım artı ücretli servis.
  - Departman şöyle belirlenir: ortak cihazda kendi departmanı, kişisel cihazda o an zimmetli olduğu çalışanın departmanı (`COALESCE` ile).
  - Ardından `GROUP BY` ile toplanır.
- **Demo:** Raporlar sayfasında Maliyet sekmesini aç. Departman grafiğini ve tablodaki "Değere oranı" sütununu göster.
- **Olası soru:** *"Cihaz başka departmana geçince geçmiş maliyet ne olur?"* Bu raporda maliyet cihazın **şu anki** departmanına sayılır; bu bir varsayım ve tablo başlığında da yazıyor. Geçmişe göre dağıtım, zimmet dönemlerine bölmeyle yapılabilir; şimdilik kapsam dışı.

## 7. Cihaz yaşam döngüsü (UNION ALL)

- **Ne:** Cihaz detayındaki "Yaşam döngüsü" sekmesi, cihazın tüm geçmişini tek bir zaman çizelgesinde gösterir: satın alma, zimmetler, iadeler, konum değişiklikleri, arızalar, bakım durumları, garanti servisi ve talepler.
- **SQL tekniği:**
  - Yedi tablodan gelen olaylar `UNION ALL` ile ortak bir sütun yapısına getirilir: zaman, tür, kişi, konu, eski değer, yeni değer, not.
  - Aynı anda olan olaylar ikinci bir sıra numarasıyla sıralanır. Örneğin devirde önce iade, sonra yeni zimmet gelir.
  - SQL yalnızca veriyi verir; Türkçe cümleyi arayüz kurar.
- **Demo:** LT-0046'nın Yaşam döngüsü sekmesini aç: 30 olay görünür. Sırayla devir, hasarlı iade, tekrarlayan arıza ve bakım olaylarını göster.
- **Olası soru:** *"Çalışan bunu görebilir mi?"* Hayır. Cihaz kendisine zimmetli olsa bile tüm geçmişi göremez, çünkü geçmişte başka çalışanların adları da var. Bu kural testte doğrulanıyor (403).

## 8. Garanti, bildirim ve denetim kaydı

- **Garanti:** Garanti durumu `v_warranty_status` view'ından gelir (60 gün kuralıyla). Garanti kapsamında servise gönderilen bir cihazın gönderim tarihi garanti süresi içinde olmalıdır; bunu `fn_warranty_service_guard` trigger'ı denetler.
- **Bildirim:** Bildirimler veritabanında saklanır: okundu/okunmadı durumu ve "tümünü okundu yap" seçeneği vardır. E-posta ya da WebSocket kullanılmaz (kapsam kararı).
- **Denetim kaydı:**
  - Yalnızca Yönetici görür.
  - Kim, ne zaman, hangi kayıtta, önceki ve yeni değer neydi bilgisini tutar.
  - UPDATE, DELETE ve TRUNCATE trigger ile herkese yasaktır, tablo sahibine bile.
- **Demo:** Denetim kayıtları sayfasında bir kaydı aç; önceki ve yeni değer JSON olarak görünür.

## 9. Görünüm: açık/koyu tema

- **Nasıl:** Tailwind 4'te her renk sınıfı bir CSS değişkeninden okunur. Koyu temada bileşenlere tek tek dokunulmadı; `index.css`'te `.dark` altında renk değişkenlerinin karşılığı yeniden tanımlandı. Tercih tarayıcıda hatırlanır.
- **Demo:** Üst çubuktaki ay simgesine bas.

## 10. Performans: INDEX ve EXPLAIN ANALYZE

- **Deney:** `database/tests/explain_analyze_demo.sql`.
- **Sonuç:** Index eklenince sorgu süresi 12,5 ms'den 0,17 ms'ye, ikinci senaryoda 20,1 ms'den 1,07 ms'ye düştü (300 bin talep ile ölçüldü).
- **Olası soru:** *"Neden her FK'ye index yok?"* Bilinçli karar: performans index'leri ölçümle kanıtlanınca ekleniyor. Aday liste `02_indexes.sql`'de yorum olarak duruyor.

---

## Örnek 15 dakikalık demo akışı

1. **(1 dk)** Giriş ekranı ve koyu tema. Projenin tek cümlelik tanımı.
2. **(2 dk)** ADMIN Dashboard'u: kartlar, grafikler, "her kartın arkasında bir view var".
3. **(3 dk)** Zimmet akışı: zimmetle, çift zimmet hatası, tutanak (bölüm 2).
4. **(2 dk)** Cihaz detayı: yaşam döngüsü ve risk kartı (bölüm 5 ve 7).
5. **(2 dk)** Risk ve yenileme sayfası ile Raporlar › Maliyet (bölüm 5 ve 6).
6. **(2 dk)** Bakım sayfası: gecikme panelleri ve takvim (bölüm 4).
7. **(2 dk)** Çalışan girişi: kısıtlı menü, `/reports` engeli, "Teslim aldım" (bölüm 1 ve 2).
8. **(1 dk)** pgAdmin'de trigger'ın işi: `UPDATE audit_logs ...` hata verir, `INSERT` ile ikinci aktif zimmet hata verir.

## Zorunlu test senaryoları nerede doğrulanıyor?

| Senaryo | Nerede |
|---|---|
| Çift zimmet engeli | `AssignmentIntegrationTest` + `uq_assignments_active_asset` |
| İade sonrası `AVAILABLE` | `AssignmentIntegrationTest` + `fn_assignments_after_return` |
| Çalışan başkasının cihazını göremez | `AssetIntegrationTest` / `AssignmentIntegrationTest` (403) |
| Çalışan kurumsal rapora giremez | `ReportIntegrationTest`, `InsightIntegrationTest` (403) |
| Pasif kullanıcı giremez | `AuthIntegrationTest` |
| Talep kapatmada açıklama zorunlu | `TicketIntegrationTest` + `ck_tickets_resolution_note` |
| Yetkisiz konum değişikliği engeli | `InventoryIntegrationTest` (BT ve çalışan 403) |
| Yarıda kalan zimmet tutarsızlık bırakmaz | `fn_transfer_asset` tek transaction + ertelenmiş I1-I5 (`vize_db_tests.sql`) |
| Geçmişli cihaz silinmez | `trg_assets_no_delete` (`vize_db_tests.sql`) |
| Audit log değiştirilemez | `trg_audit_logs_immutable` (`vize_db_tests.sql`) |

Son çalıştırmada backend'in 169 testi geçti. Veritabanı testlerinde `vize_db_tests.sql` daha önce 237/237 geçmişti.
