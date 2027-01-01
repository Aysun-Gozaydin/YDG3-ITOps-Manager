# YDG Final Projesi: Gereksinim Kontrol Listesi ve Yol Haritası

Kaynak: hocanın "CI/CD ve Yapay Zekâ Destekli Yazılım Test Otomasyonu" duyurusu.
Bir madde yalnızca çalıştığı görüldükten sonra işaretlenir.

Hedef akış: `GitHub push → Jenkins → Checkout → Build → Unit Test → Run (docker compose) → Integration Test → E2E Test → AI Agent Test → Deploy`

## Gereksinimler

| Aşama | Hocanın beklentisi | Durum | Karşılığı |
|---|---|---|---|
| Code Commit | Kod Git ile yönetilir | Var | GitHub deposu |
| Code Commit | Push, pipeline'ı otomatik tetikler | Var | GitHub webhook (ngrok tüneli açıkken): #48 push'tan 12 sn sonra "Started by GitHub push" ile başladı. Yedek: Poll SCM 5 dakikada bir bakar (#49) |
| Unit Test | JUnit ile sınıf ve metot testleri | Var | 4 dosya, 25 test: `PasswordPolicyTest`, `AssetWarrantyTest`, `LoginLockTest`, `DepartmentStatusTest` |
| Unit Test | Sonuçlar raporlanır | Var | Jenkins `junit` adımı birim (surefire) ve entegrasyon (failsafe) raporlarını Test Result'ta yayımlar, test kalsa da |
| Run | docker compose ile DB + API + Web | Var | Run aşaması: `down -v`, `up --build -d --wait`; db ve api sağlık kontrolünden geçmeden sonraki aşamaya geçilmez |
| Integration Test | Katman, veritabanı ve API etkileşimi | Var | 5 dosya, 15 test (`*ApiTest`); Jenkins'te Docker'daki PostgreSQL 16'ya bağlanır (konsolda `Database version: 16.13`) |
| E2E Test | Selenium ile kullanıcı senaryoları | Var | 3 dosya, 4 test (`*E2ETest`); Docker'daki Chromium'da koşar, kalan testin ekran görüntüsü build'e eklenir. Jenkins'te E2E Test aşamasında 4/4 (26.12) |
| AI Agent Test | Senaryo üretme, çalıştırma, log inceleme, rapor | Var | 6a var (eksik testleri bulma, Jenkins'te "AI Agent Test" aşaması); 6b var (gereksinimden senaryo üretme ve API'de deneme, aynı aşamada; #32); 6c var (build özeti ve log analizi, hattın en sonunda; #35) |
| Deploy | Otomatik paketleme, dağıtım ve doğrulama | Var | "Deploy" aşaması (`docker/canli/deploy.sh`); canlı ortam `http://localhost:25173`; ilk dağıtım #37 |
| Genel | Hata olursa sonraki aşamaya geçilmez | Var | `hata-denemesi` dalı, Jenkins işi `ydg-hata-denemesi` #1: Unit Test kaldı (24 testten 2'si), Run ve Integration Test atlandı |

## Duyurudaki maddelerin tamamı

Duyurunun hiçbir maddesi eksik kalmayacak. Teslimden önce bu tablo baştan sona kontrol edilir.

**Son kontrol: 30.12.2026.** İlk bakışta 2 madde "Kısmen" bulundu, çünkü çalıştıkları yalnızca geçici klonda görülmüştü. Aynı gün ikisi de Jenkins'te denendi (Deneme A ve B, aşağıda); 26 maddenin hepsi "Var".

| Aşama | Duyurudaki madde | Durum | Nerede |
|---|---|---|---|
| Code Commit | Kod değişikliklerinin Git ile yönetilmesi | Var | GitHub deposu, adım adım commit'ler |
| Code Commit | Commit ve push işlemleri | Var | GitHub geçmişi |
| Code Commit | Pipeline'ın otomatik tetiklenmesi | Var | Webhook (#48); tünel kapalıyken Poll SCM (#49, en çok 5 dakika gecikir) |
| Unit Test | Java sınıf ve metotları için testler | Var | `service/` altında 4 dosya |
| Unit Test | JUnit ile test senaryoları | Var | 25 test |
| Unit Test | Başarılı ve başarısız sonuçların raporlanması | Var | Başarılı: main #4 (30 test). Başarısız: `ydg-hata-denemesi` #1, `PasswordPolicyTest`'te 2 test kaldı (8 karakter, 8 boşluk) |
| Unit Test | Hata olursa pipeline'ın durması | Var | `ydg-hata-denemesi` #1: Unit Test kaldı, Run ve Integration Test atlandı |
| Integration Test | Katmanlar arası etkileşim | Var | 5 `*ApiTest` dosyası, 15 test |
| Integration Test | Veritabanı ve servis entegrasyonu | Var | Docker'daki PostgreSQL 16 |
| Integration Test | API çağrıları ve veri akışı | Var | `LoginApiTest`, `AssignmentApiTest`, `TicketApiTest` |
| Integration Test | Entegrasyon hatalarının tespiti | Var | Jenkins `ydg-deneme-a` #1: `TicketService.create`'teki öncelik kontrolü kaldırılınca `TicketCreateApiTest` K2 kaldı (403 yerine 201), sonraki 3 aşama atlandı (`docs/ajan-raporlari/deneme-a-ozet.md`) |
| E2E Test | Kullanıcı senaryolarının oluşturulması | Var | Verilen/Ne zaman/O hâlde tabloları: giriş, zimmet (BT → çalışan), destek talebi (çalışan → BT → çalışan) |
| E2E Test | Web arayüzü işlemlerinin otomatik testi | Var | Form doldurma, sihirbaz, sekme, arama, çekmece ve pencere işlemleri; seçiciler `data-testid`, `role`, `href` |
| E2E Test | Selenium ile tarayıcı otomasyonu | Var | `RemoteWebDriver` + `selenium/standalone-chromium`, beklemeler `WebDriverWait`; canlı izleme noVNC, yavaş mod `E2E_SLOW_MS`. `E2E_BROWSER=local` ile Mac'teki Google Chrome'da da 4/4 (01.01.2027, yerelde) |
| E2E Test | İşlemin başından sonuna doğrulanması | Var | Zimmet ve talep testleri birden çok kullanıcıyla giriş → işlem → çıkış → sonucu başka kullanıcının ekranında görme; Jenkins'te E2E Test aşamasında 4/4 (26.12) |
| AI Agent | Gereksinimleri analiz edip test senaryosu oluşturma | Var | 6b: `ai-agent/scenarios.py`; Jenkins #32, `docs/ajan-raporlari/build-32-senaryolar.md` |
| AI Agent | Mevcut testleri inceleyip eksikleri bulma | Var | `ai-agent/agent.py`, 4 kural; silinen test (#27) ve testsiz yeni metot (#29) Jenkins'te yakalandı |
| AI Agent | Belirlenen senaryoları uygulamada çalıştırma | Var | 6b: #32'de 17/17 senaryo Docker'daki API'de çalıştı; `docs/ajan-raporlari/build-32-senaryolar.md` |
| AI Agent | Beklenmeyen davranış ve olası hataların tespiti | Var | Jenkins `ydg-deneme-b` #1: 43 testin görmediği 500 hatasını 6b iki senaryoda yakaladı, hat durdu (`docs/ajan-raporlari/deneme-b-ozet.md`). Klonda bilerek eklenen 5 hatadan 4'ü yakalandı. Sınırı: kural uyuşmazlığı hattı durdurmaz; her build'de işaretlenen 3 uyuşmazlık modelin yanlışı (#32, #44) |
| AI Agent | Sonuçları analiz edip anlamlı rapor üretme | Var | 6c: `ai-agent/build_report.py`; her build'e `ai-agent-ozet.md` eklenir (#35), `docs/ajan-raporlari/6c/` |
| AI Agent | Hatada logları inceleyip olası nedeni değerlendirme | Var | 6c: gerçek kırmızı build kayıtları ve klondaki gerçek 500 hatası; 4 model yorumunun 2'si doğru, 1'i kısmen, 1'i yanlış (`docs/AI_AJANI_KARARLARI.md`, "6c"). Asıl hattın kırmızı build'lerinde de çalıştı: #39, #41 (`docs/ajan-raporlari/deploy/`) |
| Deploy | Uygulamanın otomatik build edilmesi | Var | Run aşaması API ve web imajlarını derler; aynı imajlar dağıtılır (#37) |
| Deploy | Paketleme ve dağıtım | Var | Docker imajı `build-<no>-<commit>` etiketiyle (#37) |
| Deploy | Test veya canlı ortama deploy | Var | Ayrı canlı ortam `ydg-canli` (#37) |
| Deploy | Deploy'un başarılı olduğunun doğrulanması | Var | Sağlık adresi, web sayfası, çalışan imajın kimliği (#37); bozuk sürümde önceki sürüme dönüş (#41) |
| Genel | Hata olursa sonraki aşamaya geçilmemesi ve raporlama | Var | `hata-denemesi` dalı, Jenkins işi `ydg-hata-denemesi` #1: Unit Test kaldı (24 testten 2'si), Run ve Integration Test atlandı; kalan testler Test Result'ta raporlandı. Sekiz aşamalı hatta: #39'da Deploy atlandı |

## Test seçme kuralları

- Testler derste işlenen konulara dayanır; her test dosyası **tek bir konuyu** gösterir.
- Her test kısa tutulur: hazırlık, işlem, kontrol. Beklenen sonuç koddan değil gereksinimden gelir.
- Derste, proje duyurusunda veya hocanın tahtasında geçmeyen ek test aracı kullanılmaz.
- Aynı şeyi ikinci kez deneyen test yazılmaz.

## Test öncelikleri

Testler önce sistemin en önemli işlerini sınar (bankada para transferi ve sonrasında bakiyenin değişmesi gibi).
Mevcut testlerin hepsi kalır; yeni test önce 1. öncelikteki boşlukları kapatır.

| Öncelik | Sistemin işi | Karşılayan testler |
|---|---|---|
| 1 | Zimmet, iade, devir | `AssignmentApiTest` (K1 zimmet, K2 çift zimmet, K3 iade, K4 devir), `AssignmentE2ETest` (BT tarayıcıdan zimmetler, çalışan cihazı kendi listesinde görür) |
| 1 | Yetki: çalışan başkasının cihazını göremez, zimmet yapamaz | `AccessApiTest` (K1 kendi cihazı 200, K2 başkasının cihazı 403, K3 zimmet denemesi 403) |
| 2 | Destek talebi | `TicketApiTest`, `TicketCreateApiTest` (çalışan öncelik veremez, yalnızca kendi cihazını bağlar; BT öncelik verir, cihaz zorunlu değil), `TicketE2ETest` (çalışan tarayıcıdan talep açar, BT açıklamayla kapatır, çalışan kapandığını ve açıklamayı görür) |
| 2 | Giriş ve hesap güvenliği | `LoginApiTest`, `LoginE2ETest`, `LoginLockTest`, `PasswordPolicyTest` |
| 3 | Garanti ve departman | `AssetWarrantyTest`, `DepartmentStatusTest` |

## Test planı

### Birim testleri (veritabanı yok)

| Dosya | Sınanan kural | Ders konusu | Durum |
|---|---|---|---|
| `PasswordPolicyTest` | Parola uzunluğu | Hafta 2: sınır değer analizi | Tamamlandı |
| `AssetWarrantyTest` | Garanti tarihleri birlikte girilir, bitiş başlangıçtan önce olamaz | Hafta 3: karar tablosu; Hafta 6: dalların tabloyla izlenmesi | Tamamlandı |
| `LoginLockTest` | 5 hatalı girişte hesap 15 dakika kilitlenir; pasif hesap doğru parolayla da giremez (G6) | Hafta 4: durum geçişi; Hafta 5: sabit saat | Tamamlandı |
| `DepartmentStatusTest` | Aktif çalışanı olan departman pasife alınamaz | Hafta 5: stub | Tamamlandı |

### Entegrasyon testleri (API + gerçek PostgreSQL), Hafta 7

| Dosya | Sınanan akış | Durum |
|---|---|---|
| `LoginApiTest` | Doğru parola 200 ve token, yanlış parola 401 ve token yok | Tamamlandı |
| `AssignmentApiTest` | Zimmetlenen cihaz `ASSIGNED` olur ve zimmet doğru çalışana yazılır; zimmetli cihaza ikinci zimmet 409 alır ve mesaj "yalnızca AVAILABLE" içerir (trigger reddeder, transaction iptal olduğu için sonrasında sorgu yapılmaz); iade edilen cihaz `AVAILABLE` olur, aktif zimmeti kalmaz; devirde cihaz A'dan B'ye geçer (A'nın aktif zimmeti 0, B'nin 1, toplam 1, cihaz `ASSIGNED`) | Tamamlandı |
| `TicketApiTest` | Açıklamasız kapatma 400 alır ve talep durumu değişmez (DB'den kontrol); açıklamalı kapatma 200 ve `CLOSED` | Tamamlandı |
| `AccessApiTest` | Çalışan kendi cihazını görür; başkasının cihazında 403 alır; zimmet yapmaya çalışınca 403 alır ve zimmet oluşmaz; mesajlar reddeden katmanı gösterir (Service / Spring Security) | Tamamlandı |

### E2E testleri (Selenium ile tarayıcı), Hafta 8

| Dosya | Kullanıcı senaryosu | Durum |
|---|---|---|
| `LoginE2ETest` | Kullanıcı giriş yapar ve ana sayfayı görür; yanlış parolada hata mesajı görür, giriş sayfasında kalır | Tamamlandı (Jenkins'te geçti) |
| `TicketE2ETest` | Çalışan talep açar, BT personeli açıklamayla kapatır, çalışan talebin kapandığını görür (benzersiz başlık; listeler başlıkla süzülür) | Tamamlandı (Jenkins'te geçti) |
| `AssignmentE2ETest` | BT personeli cihaz zimmetler; çalışan giriş yapıp cihazı kendi listesinde görür (benzersiz etiketli "Dizüstü Bilgisayar" hazırlıkta API ile oluşturulur) | Tamamlandı (Jenkins'te geçti) |

## AI test ajanı

Ollama'da çalışan ajan üç küçük parçadan oluşur:

- **6a, eksik testleri bulma:** JaCoCo raporundan ve git farkından testi olmayan metotları çıkarır. Kritik veya yeni bir metot testsizse aşama başarısız olur.
- **6b, senaryo üretme ve çalıştırma:** Gereksinimleri modele verir, model test senaryoları önerir. Ajan bunları çalışan API'de dener ve beklenenden farklı sonuçları işaretler.
- **6c, rapor ve log analizi:** Sonuçları ve hata varsa logları modele verir; olası nedenleri içeren bir rapor yazar.

Pipeline'ı durduran karar 6a'daki kapsam verisidir, modelin yorumu değildir; böylece aynı durumda sonuç hep aynı çıkar.
Hocanın sunumda isteyeceği iki deneme 6a ile yakalanır: bir testi silmek ve testsiz yeni bir metot eklemek.

## Sıradaki işler

Adım 5 tamamlandı (26.12): Jenkins'te 6 aşama yeşil, Test Result'ta 39 test (24 birim, 11 entegrasyon, 4 E2E).

1. AI ajanı 6a hazırlığı: ~~JaCoCo birleşik raporu~~ tamamlandı (26.12; 0.8.16, birim + entegrasyon tek raporda, `target/site/jacoco-merged/`). Kararlar ve kritik metotlar: `docs/AI_AJANI_KARARLARI.md`.
   AI ajanı 6a kural kısmı: ~~`ai-agent/agent.py`~~ tamamlandı (26.12; 4 kural; Kural 1 "artık çalışmayan test": silinmiş, yoruma alınmış, @Disabled; assert azalması uyarı; geçici klonda a-i senaryoları kanıtlandı). Bugün Kural 4 yüzünden kırmızı (`TicketService.create`, Aysun'un kararı).
   AI ajanı 6a model seçimi: ~~`qwen3:4b-instruct` ve `gemma3:4b` karşılaştırması~~ tamamlandı (26.12; iki tur, önceden yazılan ölçüt; seçilen `qwen3:4b-instruct`, 1. tur promptu, rol açıklaması yok; iki model de zayıf). Ayrıntı: `docs/model-karsilastirma/SONUC.md`, `tur2/SONUC.md`.
   AI ajanı 6a model bağlantısı: ~~`ai-agent/advisor.py`~~ tamamlandı (27.12; yalnızca kural sorunları ve azalan assert için; 3 çağrı, 180 sn, 2048 token; Markdown rapor; geçici klonda normal, Ollama kapalı, zaman aşımı, bozuk JSON denendi, çıkış kodu dördünde de kurallara göre).
   AI ajanı 6a Jenkins aşaması: "AI Agent Test" Jenkinsfile'a eklendi (27.12; Jenkins'tekine benzer `.env`'siz ortamda yerelde denendi). **Jenkins'te görüldü (#25, 27.12):** aşama beklendiği gibi yalnızca Kural 4 (`TicketService.create`) ile kaldı. (#24'te E2E'deki beklemesiz `type()` yüzünden atlanmıştı; düzeltildi.) Kabul listesi (`ai-agent/accepted_removals.json`) eklendi.
   `TicketCreateApiTest` (27.12): 4 test (K1-K4) geçti; geçici klonda öncelik kontrolü kaldırılınca K2, cihaz kontrolü kaldırılınca K3 kaldı. `mvn clean verify`: 24 birim, 15 entegrasyon. `--update-baseline`: yalnızca `TicketService.create` 0/18 → 14/18, düşen yok. Ajan yerelde 4 kuralı geçti.
   **Jenkins'te yeşil görüldü (#26):** 7 aşamanın tamamı geçti (AI Agent Test dahil), Test Result'ta 43 test (24 birim, 15 entegrasyon, 4 E2E).
   **Prova 1, test silme: tamamlandı.** `LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords` silindi; #27'de testler geçti (42 test), AI Agent Test yalnızca Kural 1 ile kaldı. Silme `git revert` ile geri alındı; #28 yeşil (43 test, 4 kural geçti).
   **Prova 2, testsiz yeni metot: tamamlandı.** `DepartmentService.isActive` eklendi; #29'da testler geçti (43 test), AI Agent Test yalnızca Kural 2 ile kaldı. Ekleme `git revert` ile geri alındı; #30 yeşil (43 test, 4 kural geçti).
   6a tamamlandı. Python, yalnızca standart kütüphane. JaCoCo raporu ve git farkından testsiz metotları çıkarır; kritik veya yeni metot testsizse aşama kalır.
2. ~~6a'nın Jenkinsfile'a "AI Agent Test" aşaması olarak eklenmesi ve iki deneme~~ tamamlandı (28.12).
3. AI ajanı 6b: ~~`ai-agent/scenarios.py`~~ yazıldı ve geçici klonda denendi (28.12). İlk sürüm 1/4, ikinci sürüm (işlem başına çağrı) 4/5 hata yakaladı; sağlam uygulamada 3 yanlış alarm, üçü de modelin yanlışı. Yakalanmayan öncelik hatasını `TicketCreateApiTest` K2 koruyor. BT rolü denenmedi (63 birleşimden 17'si denendi); rapor bunu yazıyor. Ayrıntı: `docs/AI_AJANI_KARARLARI.md`, "6b" bölümü.
   #31 yeşil (43 test, 4 kural geçti; 6b henüz hatta yoktu). 6b Jenkinsfile'a eklendi (28.12): 6a'dan sonraki adım, sınır 25 dk, iki rapor da build'e eklenir; `.env`'siz ortamda yerelde denendi.
   **Jenkins'te yeşil görüldü (#32, 28.12):** 7 aşama ve 43 test geçti, 6a'nın 4 kuralı geçti, 6b 17/17 senaryoyu çalıştırdı (14 uyumlu, 3 insan kontrolü, 0 sunucu hatası, 1 geçersiz). İki rapor build'e eklendi; değiştirilmemiş kopyaları: `docs/ajan-raporlari/build-32-rapor.md` ve `build-32-senaryolar.md`.
   **3 uyuşmazlık incelendi; üçünde de uygulama doğru, modelin beklentisi yanlış:** #6 ve #8, çalışan öncelik gönderdi, 403 (çalışan öncelik belirleyemez); #11, çalışan talep kapatmak istedi, 403 (talebi Admin ve BT personeli kapatır).
   6b tamamlandı.
4. AI ajanı 6c: ~~`ai-agent/build_report.py`~~ tamamlandı (29.12). Kesin bilgi beş kayıtta da doğru (#24, `ydg-hata-denemesi` #1, #15, #32, klondaki gerçek 500). Model: #15 ve 500 doğru, hata denemesi #1 kısmen, #24 yanlış; prompt sonuca göre değiştirilmedi.
   #34 yeşil (betik depoda, hatta henüz yoktu). Jenkinsfile'ın sonuna `post { always }` olarak eklendi; geçici bir Jenkins'te altı durumda build sonucunu değiştirmediği görüldü. Plandaki `timeout` adımı yeşil build'i ABORTED yaptığı için 5 dk sınırı betiğin içine alındı.
   **Jenkins'te yeşil görüldü (#35, 29.12):** 7 aşama ve 43 test geçti, `ai-agent-ozet.md` build'e eklendi, model çağrılmadı. Asıl hatta henüz kırmızı build olmadı; kırmızı durum eski kayıtlarla ve geçici Jenkins'te denendi.
5. Adım 7 Deploy: ~~`docker/canli/deploy.sh` ve "Deploy" aşaması~~ tamamlandı (29.12). Canlı ortam `http://localhost:25173`. Kararlar, sınırlar ve kanıt: `docs/DEPLOY_KARARLARI.md`.
   - #37 ve #38 yeşil: iki dağıtım, eklenen kayıt duruyor, test token'ı canlıda 401.
   - #39 kırmızı (beklenen): silinen test yüzünden AI Agent Test kaldı, Deploy atlandı, canlı değişmedi. #40 yeşil (revert).
   - #41 kırmızı (beklenen): testlerden geçen ama canlıda çalışmayan sürüm yakalandı, `build-40-edd1473`'e dönüldü. #42 yeşil (revert).
   - Aysun canlıya ilk yönetici hesabıyla (`admin@itops.local`) girdi, giriş çalışıyor (29.12).
6. Adım 8a-8b belgeler: ~~README, `docs/YDG_SUNUM.md` ve 26 maddenin kontrolü~~ tamamlandı (30.12). README'deki test komutları çalıştırıldı: 24 birim, 15 entegrasyon, 4 E2E geçti. İki "Kısmen" madde Aysun'un kararıyla Jenkins'te denendi (30.12). Beklenen sonuçlar önceden yazılmıştı, ikisi de öyle çıktı; dallar ve işler sunum için duruyor, main'e alınmadı:
   - **Deneme A** (`deneme-a-entegrasyon`, `ydg-deneme-a` #1): çalışanın öncelik kontrolü kaldırıldı. Integration Test yalnızca K2 ile kaldı (15 testten 1'i); E2E, AI Agent Test ve Deploy atlandı.
   - **Deneme B** (`deneme-b-ajan`, `ydg-deneme-b` #1): konumu olmayan cihaza konum ekleme 500 veriyor. 43 test ve 6a geçti, 6b iki sunucu hatasıyla kaldı, Deploy atlandı.
   - **Dağıtım kilidi:** iki dalda da Deploy aşaması `deploy.sh`'yi çağırmıyor (`error` veriyor), `deploy.sh` da ilk satırda 1 ile çıkıyor. Denemelerden önce ve sonra canlı aynıydı: `build-45-2546931`, konteyner kimlikleri ve başlama saatleri değişmedi.
7. Adım 7b webhook: ~~`githubPush()`, `ngrok/kural.yml`, `ngrok/tunel.sh`~~ tamamlandı (30.12). Tünel yalnızca sunumda açılır.

   | Deneme | Sonuç |
   |---|---|
   | Tünel açık, gerçek push (#48) | Webhook 1 sn'de ulaştı (200), build 12 sn sonra başladı: `Started by GitHub push by Aysun-Gozaydin`. Yeşil |
   | Tek push, tek build | #48 sürerken çalışan yoklama "already built by 48 / No changes" yazdı |
   | Aynı teslimatı yeniden gönderme | 200, "No changes"; build başlamadı |
   | Secret tanımlıyken imzasız ve yanlış imzalı push | 400 "No valid signature found"; build başlamadı |
   | Secret tanımlı değilken | Jenkins yanlış imzayı 200 ile kabul ediyordu; `tunel.sh` bu yüzden tüneli açmadı |
   | Dışarıdan `/`, `/login`, `/job/…`, `/manage` ve `GET /github-webhook/` | 404 (ngrok kuralı; Jenkins'e ulaşmaz) |
   | Tünel kapalı, gerçek push (#49) | Webhook 404 aldı; Poll SCM 128 sn sonra başlattı: `Started by an SCM change`. Sonraki yoklamada ikinci build oluşmadı |
   | ngrok ücretsiz planda adres | Açıp kapatınca aynı kaldı; ngrok belgesi de sabit olduğunu yazıyor |
8. Sunum öncesi son kontrol: tamamlandı (01.01.2027).

   | Kontrol | Sonuç |
   |---|---|
   | Pasif hesap testi (`LoginLockTest` G6) | Klonda kontrol kaldırılınca 25 birim testinden yalnızca G6 kaldı. Kapsam: `AuthService.login` 12/16 → 13/16 |
   | Gerçekçi adlar | Üç test hesabı, Selenium ve 6b kayıtları. Bütün sayfalar üç rolle gezildi; "demo, test, E2E, AI" kalmadı, ekrandaki veritabanı terimleri de kaldırıldı |
   | Üç rolle 28 işlem (Docker'daki tarayıcı) | 28/28: giriş, çıkış, cihaz ekleme, zimmet, onay, devir, iade, talep, bakım, bildirim, raporlar, yetkisiz sayfalar. 5xx yok |
   | Bulunan hata | Çıkış isteği token silindikten sonra gittiği için 401 alıyordu; düzeltildi |
   | 44 test | Yerelde 25 + 15 + 4; gerçek Chrome'da 4/4 |
   | "Test sil" ve "metot ekle" | Klonda, yerel ajan komutuyla: Kural 1 ve Kural 2 ile çıkış kodu 1; geri alınca 0 |
   | Canlı | Başlangıç verisi eklendi, yönetici hesabı değişmedi |
   | Hat | #60 ve #61 webhook ile başladı, yeşil. Sonraki build'ler Jenkins'te |

   Ekran görüntüleri: `docs/ekran_goruntuleri/final/`. 15 numara, canlı verinin geçici bir kopyasından alındı.

   Sınır: yoklama, webhook build'inin ilk saniyelerine denk gelirse ikinci build oluşabilir; görülmedi. GitHub'ın `ping` isteği 400 alır (eklenti 1.46.0 tanımıyor).
8. Sunum öncesi denetim: ~~5 art arda build, 6 gerçek Chrome turu, soğuk açılış, güvenlik, test kalitesi ve 26 madde~~ tamamlandı (01.01.2027). Bulgular, düzeltmeler ve sınırlar: `docs/CI_CD_DENETIMI.md`.
9. **Sırada: sunum provası (8c).**

## Yol haritası (22 Aralık - 1 Ocak; 2-5 Ocak yedek)

Hedef bitiş 1 Ocak (Aysun, 27.12). Tamamlanan adımların tarihleri değiştirilmedi.

| Adım | İş | Hedef tarih | Durum |
|---|---|---|---|
| 1 | Birim ve entegrasyon testlerini ayrı komutlara ayırma, `PasswordPolicyTest` | 22 Aralık | Tamamlandı |
| 2 | Kalan 3 birim testi | 23-24 Aralık | Tamamlandı |
| 3 | 3 entegrasyon testi | 25-26 Aralık | Tamamlandı |
| 4a | Eski testlerin silinmesi | 26 Aralık | Tamamlandı |
| 4b | Jenkins: Checkout, Build, Unit Test; Poll SCM ile tetikleme | 27 Aralık | Tamamlandı |
| 4c | docker compose ile DB + API + Web; pipeline'da Run ve Integration Test | 28-29 Aralık | Tamamlandı |
| 4d | Hata denemesi: bozuk kodda pipeline'ın durduğunun kanıtlanması | 25 Aralık | Tamamlandı |
| 5 | 3 Selenium testi ve pipeline'a eklenmesi | 30-31 Aralık | Tamamlandı |
| 6a | AI test ajanı: eksik testler (kurallar, model, Jenkinsfile'da "AI Agent Test") | 27 Aralık | Tamamlandı |
| 6b | AI test ajanı: senaryo üretme ve çalıştırma | 28 Aralık | Tamamlandı |
| 6c | AI test ajanı: rapor ve log analizi | 29 Aralık | Tamamlandı |
| 7a | Deploy, doğrulama ve geri dönüş | 29 Aralık | Tamamlandı |
| 7b | ngrok ile webhook | 29 Aralık | Tamamlandı (30 Aralık) |
| 8a | Boş gün ya da README | 30 Aralık | Tamamlandı |
| 8b | Belgeler ve duyurudaki 26 maddenin kontrolü | 31 Aralık | Tamamlandı (30 Aralık) |
| 8c | Sunum provası | 1 Ocak | |
| – | Yedek | 2-5 Ocak | |

## Adım 1 test tasarımı: parola kuralı

Gereksinim: en az 8 karakter, en fazla 72 bayt, yalnızca boşluktan oluşamaz.

| Bölge / sınır | Girdi | Beklenen |
|---|---|---|
| Değer yok | `null` | Ret, "en az 8 karakter" |
| Çok kısa | 0 karakter | Ret, "en az 8 karakter" |
| Alt sınırın hemen dışı | 7 karakter | Ret, "en az 8 karakter" |
| Alt sınır | 8 karakter | Kabul |
| Alt sınırın hemen içi | 9 karakter | Kabul |
| Üst sınırın hemen içi | 71 bayt | Kabul |
| Üst sınır | 72 bayt | Kabul |
| Üst sınırın hemen dışı | 73 bayt | Ret, "en fazla 72 bayt" |
| Karakter az, bayt fazla | `ş` × 37 (74 bayt) | Ret, "en fazla 72 bayt" |
| Yalnızca boşluk | 8 boşluk | Ret, "yalnızca boşluktan" |
