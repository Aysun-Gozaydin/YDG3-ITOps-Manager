# CLAUDE.md | ITOps Manager Ana Referans Belgesi

Bu dosya geliştirme boyunca uyulacak ana referanstır. Her yeni oturumda önce bu dosya okunur. Önemli bir karar değişirse (kullanıcı onayıyla) burası güncellenir.

**Kaynak:** Kullanıcının "Ana Proje Tanımı, Teknik Gereksinimler ve Geliştirme Yol Haritası" dokümanı. Hedef sistem: o dokümandaki tüm modüller. Dönem ödevi olduğu için kurumsal aşırı karmaşıklıktan kaçınılır.

## YDG Final Projesi (güncel iş, önce burayı oku)

Bu depo, Yazılım Doğrulama ve Geçerleme (YDG) dersinin final projesidir. Uygulama hazırdır; asıl iş testler ve CI/CD'dir.
Sıradaki iş için bölüm 9 değil, bu bölüm ve `docs/YDG_KONTROL_LISTESI.md` geçerlidir. Teslim: 5 Ocak 2027 civarı.

**Hedef akış (hocanın tahtası):** GitHub push → Jenkins → Checkout → Build → Unit Test (JUnit) → Run (docker compose ile DB + API + Web) → Integration Test → E2E Test (Selenium) → AI Agent Test → Deploy. Bir aşama başarısızsa pipeline durur, deploy edilmez.

**Hocanın sınıfta söyledikleri**
- Commit'ler 2-3 haftaya yayılmalı. Tek dev commit veya sahte geçmiş kalma sebebidir.
- Yapay zekâ kullanmak serbesttir, ama sunumda kodunu açıklayamayan 0 alır. Sunum final haftasında tek gündür.
- Prompt'ların repoda tutulması önerilir.
- AI ajanının görevi test yazılmamış kodu bulup analiz etmektir. Sunumda hoca "şu testi sil" veya "yeni metot ekle" diyecek; ajan bunu yakalamalı ve aşama başarısız olmalı.

**Eksiksizlik kuralı:** Hocanın duyurusundaki hiçbir madde eksik kalmayacak. Her adımdan önce `docs/YDG_KONTROL_LISTESI.md` içindeki "Duyurudaki maddelerin tamamı" tablosuna bakılır. AI ajanı bu yüzden eksik testleri bulmanın yanında senaryo üretir, çalıştırır, logları inceler ve rapor yazar.

**Kesinleşen altyapı kararları (Aysun, 25.12.2026)**
- CI aracı Jenkins. Mac'te Homebrew ile kurulu (`jenkins-lts`), port 8081 (8080'i backend kullanıyor). Başlatma: `nohup jenkins-lts --httpListenAddress=127.0.0.1 --httpPort=8081 > ~/Library/Logs/ydg-jenkins.log 2>&1 &` (terminalden; Claude açarsa oturumdan ayrı süreç olarak, üst süreci 1 olmalı, yoksa oturumla birlikte kapanır).
- Docker Desktop: PostgreSQL + Spring Boot + React ve Selenium'un Chrome'u için. Kurulu (Docker 29.3.1, Compose v5.1.0). Bu karar, aşağıdaki eski "Docker yok" notlarının yerine geçer.
- Tetikleme: GitHub webhook (`githubPush()`) ve yedek olarak 5 dakikada bir Poll SCM (Aysun, 30.12.2026). ngrok yalnızca `/github-webhook/` yolunu açar ve yalnızca demo sırasında çalıştırılır; Jenkins girişi açık kalır. Tünel: `ngrok/tunel.sh ac | kapat | durum` (kural: `ngrok/kural.yml`); Jenkins yanlış imzayı reddetmiyorsa açılmaz. Webhook secret'ı `ydg-github-webhook-secret` (Jenkins Credentials) ile GitHub webhook ayarında aynıdır. GitHub'ın `ping` isteği hep 400 alır (eklenti tanımıyor), sorun değildir.
- Deploy: yerelde docker compose. Render yalnızca vakit kalırsa.
- AI modeli: Ollama (yerel). Kurulu (0.40.16), servis olarak çalışıyor; model seçimi Adım 6'da.
- AI ajanı Python ile, yalnızca standart kütüphaneyle yazılır (Aysun, 26.12.2026): pip paketi kurulmaz; Ollama'ya `urllib.request` ile HTTP isteği atılır, JaCoCo XML raporu `xml.etree.ElementTree` ile okunur.
- Parolalar Jenkins Credentials içinde durur; Jenkinsfile'a ve repoya yazılmaz.

**Çalışma biçimi**
- Her oturumda önce `docs/YDG_KONTROL_LISTESI.md` ve `git status` / `git log` okunur, kalınan yer söylenir.
- Aysun'a soru sorulurken düz yazı yerine seçenekli soru aracı (AskUserQuestion) kullanılır; önerilen seçenek belirtilir.
- Bir seferde tek küçük adım yapılır (genelde tek test dosyası). Sonra durulur ve Aysun'un onayı beklenir.
- Her testten önce kural ve test tablosu gösterilir; sonra kısa Türkçe açıklama, hocanın sorabileceği sorular ve bir "kendini dene" sorusu verilir.
- Adım, test gerçekten çalışıp geçtikten sonra tamamlandı sayılır; kontrol listesi o zaman güncellenir.
- Yapılabilen her şeyi Claude yapar (Aysun, 29.12.2026). Docker Desktop, Ollama, Jenkins ve docker compose kapalıysa Claude açar.
- Hoca commit geçmişine bakacaktır: her adım kendi anlamlı Türkçe mesajıyla ayrı, küçük commit olur. Commit ve push'u Claude atar: yalnızca ilgili dosyalar, `main` dalı. Force push yapılmaz; commit tarihi ve geçmiş değiştirilmez.
- Push'tan sonra Jenkins build'i kayıtlarından (`~/.jenkins/jobs/ydg-itops-manager/builds/<no>`) bitene kadar izlenir. Beklenmeyen kırmızıda neden bulunup Aysun'a söylenir; test silinmez, zayıflatılmaz, kabul listesine eklenmez.
- Parolalar ekrana, dosyaya veya commit'e yazılmaz. Docker volume'u ve başka projelerin verisi silinmez (Jenkins hattının kendi `down -v` adımı bunun dışındadır).
- Mimariyi, test kapsamını veya bir kuralı değiştiren kararlar Aysun'a seçenekli sorulur.

**Test kuralları**
- Yalnızca derste işlenen konular ve duyurudaki araçlar: JUnit 5, Selenium. Mockito yalnızca stub gerektiğinde (`mock` + `when`). PIT, Testcontainers gibi ek araç önerilmez. JaCoCo yalnızca AI ajanına kapsam verisi sağlamak için kullanılır.
- Bir dosya tek konuyu gösterir. İsimler `should...` ile başlar; tablo varsa `k1_`, `g1_` gibi kural numarası başa yazılır.
- Testler kısa ve düz olur (hazırlık, işlem, kontrol). `Assertions.assertEquals`, `assertThrows` kullanılır. Örnek biçim: `PasswordPolicyTest`, `AssetWarrantyTest`, `LoginLockTest`.
- Beklenen sonuç koddan değil gereksinimden gelir. Reddedilen işlemden sonra verinin değişmediği de kontrol edilir.
- Test öncelikleri: 1) zimmet, iade, devir ve yetki; 2) destek talebi, giriş ve hesap güvenliği; 3) garanti ve departman. Yeni test önce 1. öncelikteki boşlukları kapatır. Mevcut testler silinmez. Hangi testin hangi önceliği karşıladığı `docs/YDG_KONTROL_LISTESI.md`'deki "Test öncelikleri" tablosundadır.

**Prompt günlüğü:** `docs/PROMPT_GUNLUGU.md`. Sonuç doğuran önemli bir prompt'tan sonra Claude onu daha düzgün ve eksiksiz yazar; önceki durum, amaç ve sonuçla birlikte gösterip "Bunu günlüğe ekleyeyim mi?" diye sorar. Onaydan sonra ekler. Her prompt kaydedilmez.

**Teknik notlar**
- `mvn clean test` veritabanı istemez. `mvn clean verify` için `iots_manager_test` ve `DB_PASSWORD` gerekir.
- Entegrasyon testlerini seçen desen `*ApiTest`'tir (`backend/pom.xml`): surefire bu dosyaları hariç tutar (`mvn clean test`), failsafe çalıştırır (`mvn verify`; Jenkins'te `mvn failsafe:integration-test failsafe:verify`). Yeni entegrasyon testi bu adla bitmelidir.
- Docker (`docker-compose.yml`): db `127.0.0.1:15432`, api `127.0.0.1:18080`, web `127.0.0.1:15173`. Gizli değerler `.env`'de (git dışı, adlar `.env.example`'da). Şema `docker/db/init.sh` ile yalnızca volume ilk kurulurken yüklenir; yeniden kurmak için `docker compose down -v`. db sağlık kontrolü `pg_isready -h 127.0.0.1` ile TCP'den bakar, çünkü imaj SQL dosyalarını yüklerken geçici olarak yalnızca socket'ten cevap verir.
- Test DB adresi `TEST_DB_URL` ile değişir (`application-test.properties`); verilmezse Mac'teki `localhost:5432` (PostgreSQL 14). Jenkins `localhost:15432`'deki Docker test DB'sini kullanır (PostgreSQL 16). Kanıt: test günlüğündeki Hibernate `Database version` satırı.
- Test hesapları (`docker/db/e2e_users.sql`; Selenium ve 6b kullanır, parola `E2E_PASSWORD`): `serkan.aydemir` ADMIN, `derya.kocak` IT_STAFF, `emre.yalcin` EMPLOYEE (`@itops.local`). Testlerin oluşturduğu kayıtlar gerçekçi ad ve tarih-saat eki alır (`LT-270101-213541`). Arayüzde "demo, test, E2E, AI" ve veritabanı terimi görünmez.
- Güncel sayı: 25 birim, 15 entegrasyon, 4 E2E, toplam 44 (#60'tan beri; eski build kayıtlarındaki 43 değiştirilmez).
- E2E (Selenium): `*E2ETest` dosyaları birim ve entegrasyon komutlarında çalışmaz; kendi komutu `mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify` (raporlar `target/e2e-reports`, kalan testin ekran görüntüsü `target/e2e-screenshots`). Tarayıcı compose'daki `browser` servisi (`selenium/standalone-chromium`, arm64): sanal ekran 1280x800, WebDriver `127.0.0.1:14444`, canlı izleme `http://localhost:17900/?autoconnect=1&resize=scale`. Yavaş izleme modu `E2E_SLOW_MS` (ör. 800; varsayılan 0, Jenkins'te beklenmez). Ortak kısım `E2ETestBase` (tarayıcı açma/kapatma, giriş, çıkış, tıklama, yavaş mod). Seçiciler görünüm sınıflarına bağlanmaz: `name`, `type`, `role`, `href` veya `data-testid` kullanılır (`new-assignment`, `wizard-next`, `wizard-submit`, `user-menu`, `logout`, `my-asset-card`; talepler: `new-ticket`, `ticket-title`, `ticket-search`, `tab-<anahtar>`, `ticket-action-<DURUM>`, `close-note`, `close-confirm`, `resolution-note`). Hazırlık API'si `API_URL` (varsayılan `http://localhost:18080`). Site `http://web` adresinden açılır; parola `E2E_PASSWORD`'dan gelir. Değiştirilebilir adresler: `SELENIUM_URL`, `APP_URL`. `E2E_BROWSER=local`: Mac'teki Google Chrome, görünür pencere, geçici profil, site `http://localhost:15173` (varsayılan `docker`; Jenkins onu kullanır). Çalışırken klavyeye dokunulmaz, yazılanlar forma karışır.
- JaCoCo 0.8.16 (`backend/pom.xml`): ajan surefire ve failsafe `argLine`'ında sabit (`jacoco-unit.exec`, `jacoco-it.exec`), çünkü Jenkins failsafe hedeflerini doğrudan çağırır ve `prepare-agent` orada çalışmazdı. E2E profilinde kapalı. Birleşik rapor `target/site/jacoco-merged/jacoco.xml`; `mvn verify` üretir, tek başına: `mvn jacoco:merge@merge-results jacoco:report@merged-report`. AI ajanı kararları: `docs/AI_AJANI_KARARLARI.md`. Ajan: `python3 ai-agent/agent.py --base <commit>` (0 sorun yok, 1 kural ihlali, 2 çalışamadı; çıkış kodunu yalnızca kurallar belirler). Kural sorunları ve azalan assert uyarıları için `qwen3:4b-instruct` riski açıklar ve test önerir (`ai-agent/advisor.py`, en fazla 3 çağrı, 180 sn, 2048 token; `--no-ai` ile kapanır); rapor `backend/target/ai-agent-rapor.md`; kayıtlı dal kapsamları `ai-agent/critical_methods.json`, yalnızca Aysun `--update-baseline` ile günceller. Bilinçli silinen test `ai-agent/accepted_removals.json`'a gerekçeyle yazılır (yalnızca base'den sonra eklenen kayıt geçerli). Jenkins'te "AI Agent Test" aşaması (E2E'den sonra): base = `checkout scm` haritasındaki `GIT_PREVIOUS_SUCCESSFUL_COMMIT` (yoksa `HEAD`), birleşik raporu üretir, model öncesi `browser` konteynerini etiketle durdurur ve sonra başlatır, iki raporu arşivler, 25 dk sınır. 6b: `python3 ai-agent/scenarios.py` (`E2E_PASSWORD` gerekir; model gereksinimden senaryo üretir, `localhost:18080`'de denenir; rapor `backend/target/ai-agent-senaryolar.md`; çıkış 0 devam, 1 API 5xx, 2 çalışamadı; uyuşmazlık hattı durdurmaz). Jenkins'te 6a'dan sonra aynı aşamada çalışır; 6a kalırsa çalışmaz. 6c: `python3 ai-agent/build_report.py --build-dir ~/.jenkins/jobs/<iş>/builds/<no>` (eski build; `--no-ai` ile modelsiz). Jenkins'te en sondaki `post { always }` içinde `--docker` ile çalışır; build sonucunu değiştirmez, rapor `backend/target/ai-agent-ozet.md`. Kesin bilgiyi Python çıkarır, gizli değerleri siler; model yalnızca yeşil olmayan build'de yorum yazar. 5 dk sınırı betiğin içindedir: Jenkins'in `timeout` adımı `catchError` içinde bile build'i ABORTED yapar.
- Canlı ortam (kararlar ve kanıt: `docs/DEPLOY_KARARLARI.md`; `docker-compose.canli.yml`, proje `ydg-canli`): web `http://localhost:25173`; API ve veritabanı dışarı açılmaz. `docker/canli/deploy.sh` (Jenkins "Deploy" aşaması) test konteynerlerinin imajını `build-<no>-<commit>` diye etiketler, yeniden derlemeden kurar, doğrular; doğrulama kalırsa önceki sürüme döner ve aşama kırmızı olur. Volume `ydg-canli_db-data` `external` ve kalıcıdır: **silinmez**. Başlangıç verisi `docker/canli/baslangic_verisi.sql` bir kez elle yüklendi (01.01.2027; yedek `~/ydg-canli-yedek/`, geri alma `docs/DEPLOY_KARARLARI.md`), yeniden çalıştırılmaz. İlk yönetici `admin@itops.local` yalnızca ilk kurulumda açılır; geçici parola `ydg-canli-admin-password`. `ydg-canli-postgres-password` ilk kurulumdan sonra yalnızca Jenkins'te değiştirilirse API veritabanına bağlanamaz. Şema değişikliği canlıya elle uygulanır. Yerel deneme: `CANLI_PROJE` ve `CANLI_PORT` ile ayrı proje. Uzun işlerde `caffeinate -i` (Mac uyursa iş durur).
- Compose proje adı sabit (`name: ydg-itops`): Jenkins ve yerel komutlar aynı konteynerleri ve aynı volume'u kullanır; Jenkins'in her build'deki `down -v` komutu yerel veritabanını da yeniden kurar. Jenkins Credentials (`ydg-postgres-password`, `ydg-jwt-secret`, `ydg-e2e-password`) `.env` ile aynı değerleri taşır.

**Eski testler:** Önceki dersten kalan testler silinecek (Aysun'un kararı, 25.12.2026). Repoda yalnızca YDG planındaki testler ve onların kullandığı yardımcılar (`TestData`, `TestSecrets`) kalır. Silmeden önce dosya listesi gösterilip onay alınır; silme ayrı bir commit olur.

## 0. Çalışma kuralları (kısa)

- Önce mevcut dosyaları incele, sonra değiştir. Çalışan şeyi gereksiz yeniden yazma.
- **Kullanıcı onayı olmadan** ana mimariyi, kesinleşmiş iş kurallarını veya veritabanı şemasını değiştirme. Kararları sessizce değiştirme.
- Bir özellik yalnızca kodu yazılmış **ve çalıştığı doğrulanmışsa** "tamamlandı" olur. Test edilmeyen şeyi test edilmiş gösterme.
- Bir seferde az dosya değiştir. Kod yazmadan önce ne yapılacağını kısaca söyle. Her önemli adımdan sonra derle/test et.
- Gereksiz tablo, sınıf, bağımlılık ekleme. Aynı iş kuralını Java ve SQL'de gereksiz tekrarlama.
- Güvenlik ve veri bütünlüğü backend ve veritabanında garanti edilir (frontend'de gizleme yetmez).
- Bilinmeyeni/varsayımı açıkça belirt.
- Kullanıcı öğrenmek ve hocaya açıklamak istiyor: Türkçe, kısa, örnekli açıkla; tüm projeyi tek seferde üretme.
- **İsimlendirme:** tablo/sütun/sınıf/değişken/metot/enum/API isimleri İngilizce. DB `snake_case` (tablolar çoğul), Java alan/metot `camelCase`, sınıf `PascalCase`, durum değerleri `UPPER_SNAKE_CASE`. Dokümanlar Türkçe. Doküman dosya adları Türkçe kalır (mevcut yapı).

## 1. Teknoloji yığını

- Backend: Java 25, Spring Boot **3.5.6**, Maven, Spring Web, Spring Data JPA, Hibernate, Bean Validation, JUnit 5, Mockito. Final: Spring Security + JWT + BCrypt.
- Veritabanı: PostgreSQL (şema SQL dosyalarıyla yönetilir, `ddl-auto=validate`), pgAdmin.
- Frontend (final): React, Tailwind CSS, Axios, Recharts.
- Araçlar: VS Code / IntelliJ, Git/GitHub, Postman. Docker/bulut/mikroservis **yok**.
- Mimari: React → Axios → REST → Controller → Service → Repository → JPA → PostgreSQL. İş mantığı Service'te. Entity API'de doğrudan dönmez, DTO kullanılır.

## 2. Roller (tam 3 rol)

- **Admin:** her şey; kullanıcı/hesap onayı, departman, çalışan, cihaz, zimmet, **cihaz konumu değiştirme (yalnızca Admin)**, talep atama, bakım, garanti, satın alma/tedarikçi, audit log, kurumsal raporlar, yedek/geri yükleme.
- **BT Personeli:** kurum genelinde cihaz ve talep yönetimi (yalnızca atanmış taleple sınırlı DEĞİL), zimmet/iade, arıza kaydı, talep çözme/kapatma, bakım, garanti, teknik raporlar. Konum değiştiremez.
- **Çalışan:** kendi profili, cihazları, zimmet geçmişi, talep açma/görme/yorum, teslim edilen cihazı onaylama, bildirimler. Başkasının verisini göremez. Öncelik belirleyemez. Kurumsal maliyet/personel raporlarını göremez.

## 3. İş kuralları (kesinleşmiş)

- **Cihaz durumları:** `AVAILABLE, ASSIGNED, IN_MAINTENANCE, FAULTY, RETIRED`. Sistem otomatik güncelleyebilir; Admin/BT manuel değiştirebilir; manuel değişiklikler audit log'a yazılır. Emekli cihaz silinmez.
- **Zimmet:** geçmişi koruyan olay modeli (`assignments`). Teslimde: çalışan, cihaz, tarih, fiziksel durum, açıklama, teslim eden, teslim alan, çalışan onayı. İadede: tarih, iade eden, iadeyi yapan Admin/BT, fiziksel durum, hasar açıklaması. İade yetkisi yalnızca Admin/BT. **İade tamamlanınca cihaz otomatik `AVAILABLE`**; yetkili isterse ayrıca `FAULTY` yapar. Zimmet/iade/devir tek transaction. Bir cihazın aynı anda en fazla bir aktif zimmeti olur. Dijital form hukuki e-imza değildir. Aksesuar takibi yok.
- **Konum:** bina/kat/oda ayrı tutulur, eski/yeni konum tarihleriyle `asset_location_history` tablosunda saklanır.
- **Satın alma:** `suppliers`, `purchases`; bir satın almaya birden çok cihaz bağlanabilir. Fatura dosyası yüklenmez, yalnızca fatura no/belge bilgisi.
- **Destek talebi:** cihaza bağlanabilir (zorunlu değil). Kategoriler: donanım, yazılım, ağ, diğer. Öncelik `LOW/MEDIUM/HIGH/CRITICAL` (çalışan belirleyemez). Durum `OPEN/IN_PROGRESS/WAITING/RESOLVED/CLOSED`. Atama/yeniden atama manuel (Admin/BT). Yorumlar ve durum geçmişi **ayrı** saklanır. Her durum değişikliğinde tarih + kullanıcı kaydedilir. **Kapatırken çözüm/kapanış açıklaması zorunlu.** İlk sürümde SLA, anket, dosya eki ve talep yeniden açma YOK.
- **Arıza kaydı:** talepten ayrı. Bir cihazla ilişkili, isteğe bağlı talebe bağlı. Alanlar: tür, açıklama, tespit tarihi, neden, yapılan işlem, sonuç. Durum `OPEN/INVESTIGATING/RESOLVED/UNRESOLVED`. Tekrarlayan arızalar raporlanır (basit, tahmin sistemi yok).
- **Bakım:** türler önleyici ve düzeltici. Durum `PLANNED/IN_PROGRESS/WAITING/COMPLETED/CANCELLED`, durum değişiklikleri tarihleriyle geçmişe yazılır. Bakım personele atanır, yapılan işlem/parça/maliyet/garanti kapsamı tutulur, talebe ve (gerektiğinde) arızaya bağlanabilir.
- **Garanti:** başlangıç/bitiş tarihi; bitime 60 ve 30 gün kala bildirim; garanti servis kayıtları (firma, tarih, açıklama, garanti kapsamında mı).
- **Bildirim:** DB'de saklanır; türler bilgi/uyarı/kritik; kullanıcıya veya role gider; okundu/okunmadı/tümünü okundu; geçmiş korunur. Zamanlanmış üretim için Spring scheduled job. E-posta/WebSocket yok.
- **Audit Log:** kullanıcı, zaman, işlem türü, etkilenen tablo/kayıt, önceki/yeni değer. Değiştirilemez/silinemez. IP ve işlem nedeni zorunlu değil.
- **Hesap/güvenlik (final):** Admin hesap açar; çalışan başvurur, Admin onaylamadan aktif olmaz; ilk girişte parola değişimi; başarısız girişte geçici kilit; parola sıfırlama; pasif kullanıcı giremez; BCrypt; endpoint bazlı rol yetkisi.
- **Silme politikası:** çalışan/departman/cihaz fiziksel silinmez (pasifleştir/RETIRED). Talep, bakım, zimmet, konum geçmişi korunur.
- **Yedekleme:** manuel yedek ve geri yükleme yalnızca Admin, PostgreSQL araçlarıyla.
- **Raporlar:** 3 rol için ayrı dashboard (final). Rapor listesi ve rol yetkisi ana dokümanın bölüm 6.13'üne uygundur. PDF/Excel dışa aktarma ileri sürüm.

## 4. SQL hedefleri (her tekniğin gerçek senaryosu olmalı)

JOIN, GROUP BY/HAVING, subquery, CTE, VIEW (aktif zimmetler, açık talepler, garanti yaklaşan, departman raporu), FUNCTION (cihaz toplam bakım maliyeti, talep çözüm süresi), TRIGGER (durum geçmişi, DB seviyesi kontroller; Java ile çakışmayacak), TRANSACTION (zimmet/iade/devir), INDEX (sık sorgulara göre), EXPLAIN ANALYZE.

## 5. Vize ve final sınırı

**Vize (temel çalışan MVP):** analiz/tasarım (ER, PK/FK, kısıtlar, normalizasyon); PostgreSQL öncelikli tablolar `departments, employees, users, roles/rol modeli, asset_categories, assets, assignments, support_tickets, ticket_comments, ticket_status_history`; backend temeli (bağlantı, Entity, Repository, Service, Controller, DTO, CRUD, doğrulama, merkezi hata yönetimi); temel senaryolar (departman/çalışan/cihaz oluştur, listele, zimmet, iade, talep oluştur/listele/durum güncelle); temel SQL (JOIN, GROUP BY, HAVING, alt sorgu, rapor); Postman testleri ve en az bir uçtan uca senaryo. Frontend ve gelişmiş bildirim/rapor şart değil. Öncelik: doğru veritabanı tasarımı ve gerçekten çalışan akışlar.

**Final:** (A) login/JWT/Spring Security/rol/onaylı kayıt/parola/kilit; (B) teknik özellik tabloları, konum geçmişi, satın alma, tedarikçi, garanti, garanti servis; (C) dijital zimmet onayı, devir, iade fiziksel durum, transaction; (D) arıza kayıtları, tekrarlayan arıza raporu, bakım planlama/durum geçmişi/maliyet/servis; (E) bildirim merkezi, audit log; (F) React (3 dashboard, envanter, zimmet, talepler, bakım takvimi, bildirim, kullanıcı/departman, raporlar); (G) VIEW/FUNCTION/TRIGGER/INDEX/EXPLAIN ANALYZE/karmaşık raporlar; (H) JUnit, Mockito, PostgreSQL entegrasyon, yetkilendirme, bütünlük testleri, Postman, rol senaryoları, backup/restore denemesi.

**Zorunlu test senaryoları:** çift zimmet engeli; iade sonrası `AVAILABLE`; çalışan başkasının cihazını göremez; çalışan kurumsal rapora giremez; pasif kullanıcı giremez; talep kapatmada açıklama zorunlu; yetkisiz konum değişikliği engeli; yarıda kalan zimmet tutarsızlık bırakmaz; geçmişli cihaz silinmez; audit log değiştirilemez.

### Aşama numaraları ve vize/final ilişkisi

İki ayrı sınıflama vardır, birbirine karıştırılmaz:
- **Aşama 1-6:** çalışma sırası (iskelet, tasarım, PostgreSQL bağlantısı + Entity, backend katmanları, SQL/raporlama, ileri SQL).
- **Vize / final:** ders teslim ayrımı. Genel eşleme: Aşama 1-5 vize hedefi; Aşama 6 ile güvenlik, genişletilmiş envanter, frontend, bildirim ve audit log final hedefi. Kesin sınırı ders takvimine göre kullanıcı belirler.
- Ana dokümanın "Claude Code" ifadeleri bu çalışma ortamı için geçerlidir; `CLAUDE.md` proje kökündedir.

**Kapsam notu:** İlk talimat "frontend, Docker, JWT yok" diyordu. Ana doküman JWT/Spring Security ve React'i **final** kapsamına alır; vizede yoktur. Docker/bulut/mikroservis hâlâ yok.

## 6. Mevcut durum (2026-11-15, Employee/Department sonrası)

Tablo: ✅ doğrulanmış tamamlandı, 🔶 onay bekliyor, ⬜ başlanmadı.

| İş | Durum | Not |
|---|---|---|
| Aşama 1: Spring Boot iskeleti | ✅ | Kullanıcı kendi makinesinde doğruladı. Maven 3.9.11 artık bu ortamda da çalışıyor. |
| Veritabanı v4 (vize): `01_schema.sql` (22 tablo), `02_indexes.sql`, `03_views.sql` (9), `04_functions.sql` (6), `05_triggers.sql`, `06_sample_data.sql`, `99_drop_all.sql` | 🔶 | PostgreSQL 16.15'te kuruldu; 162 kısıt, 38 index, 37 trigger + 3 constraint trigger. Kullanıcı onayı bekleniyor. |
| `database/tests/vize_db_tests.sql` | 🔶 | 237/237 geçti (drop+reinstall sonrası da). Mutasyon testi: bozuk kopyada 22 düştü. |
| EXPLAIN ANALYZE deneyi | 🔶 | `tests/explain_analyze_demo.sql`: 12,5 -> 0,17 ms ve 20,1 -> 1,07 ms (300k talep). |
| Dokümanlar (`VERITABANI_TASARIMI`, `ER_DIYAGRAMI` + `er_diyagrami.png`, `KISITLAR_VE_ILISKILER`, `BILGI_NOTU`, `GELISTIRME_PLANI`, `README`) | 🔶 | v4 ile tutarlı. ER ve kısıt listesi katalogdan üretildi. |
| Spring bağlantısı + ilk Entity'ler (Department, Employee, AssetCategory), `/api/health` | ✅ | Kullanıcının makinesinde, PostgreSQL 14.18 (`iots_manager`). |
| User & Authentication (`docs/ASAMA2_GOREV.md`): `User` entity, JWT (jjwt 0.12.6), Spring Security, `/api/v1/auth/*`, `/api/v1/users/*` | ✅ | 2026-11-15. `mvn clean test`: 61/61 geçti. Gerçek uygulama başlatıldı (401/200 doğrulandı). Ayrıntı: `docs/AUTHENTICATION_AND_USER.md`. |
| Test veritabanı `iots_manager_test` (01-05 yüklü, örnek veri yok) | ✅ | Entegrasyon testleri yalnızca burada, `@Transactional` ile geri alınır. Diğer DB'lere (iots_manager, boutique_db, butiksite, cms, lms) test verisi yazılmaz. |
| Employee & Department yönetimi (`docs/EMPLOYEE_AND_DEPARTMENT.md`): `/api/v1/departments`, `/api/v1/employees`, `DatabaseErrorMapper`, `LastAdminGuard` | ✅ | 2026-11-15. `mvn -o clean test`: 102/102 geçti (41 yeni). Entegrasyon yalnızca `iots_manager_test`. Çalışan uygulamada (kullanıcının penceresinde) Postman ile elle denenmedi. |
| İlk ADMIN gerçek parolası | ✅ | 2026-11-15: API üzerinden değiştirildi (login 200 → change-password 204 → yeni parolayla login 200, `mustChangePassword=false`; eski parola 401). Parolalar ortam değişkenlerinde, dosyada yok. |
| Frontend adım 1 (`frontend/`): Vite 8 + React 19 + Tailwind 4 + Axios + React Router 7; giriş, parola değiştirme, korumalı ana sayfa; `/api` için Vite proxy (backend CORS yok); token yalnızca `sessionStorage` | 🔶 | 2026-11-15. `npm run build` geçti; proxy üzerinden login/me/logout curl ile doğrulandı. Tarayıcıda tıklayarak denenmedi. |
| Frontend adım 2 (görsel tasarım): iki kolonlu giriş, uygulama kabuğu (daraltılabilir menü, mobil çekmece, kullanıcı menüsü), rol bazlı menü, Dashboard (Recharts), Departmanlar/Çalışanlar listeleri, EMPLOYEE için Profilim. Ek paketler: `recharts`, `lucide-react`. Tasarım: brand (indigo) + slate, sistem fontu | 🔶 | 2026-11-15. `npm run build` uyarısız geçti. Headless Chrome ile ADMIN akışı doğrulandı, ekran görüntüleri `docs/ekran_goruntuleri/`. EMPLOYEE görünümü (Profilim) parolası bilinmediği için canlı denenmedi. |
| Asset modülü (`docs/ASSET.md`): `Asset`/`AuditLog` entity, `/api/v1/assets`, `/api/v1/asset-categories`, `AuditLogService` (ilk audit log yazımı) | ✅ | 2026-11-16. `mvn -o clean test`: 127/127 geçti; `AssetIntegrationTest` 5/5 `iots_manager_test`'te, `ddl-auto=validate` uyumlu. Postman ile elle denenmedi; `ASSET.md` bölüm 2 kararları onay bekliyor. |
| 2026-11-16 büyük oturum: fazlar 1-7 — cihaz (teknik özellik, konum, tedarikçi, satın alma), zimmet/iade/devir/onay, destek talebi, 3 dashboard + raporlar, bakım/arıza/garanti servis, bildirim merkezi + zamanlanmış üretim, denetim kayıtları, kullanıcı/çalışan/departman yönetim ekranları | ✅ | `mvn -o clean test`: **166/166**; `npm run build` geçti; her faz curl ile gerçek backend'de (iots_manager) denendi; rol senaryoları + uçtan uca senaryo **43/43** (iots_manager_test, ayrı backend 8081). Ayrıntı, kararlar, açık sorunlar: `docs/ILERLEME.md`; API: `docs/BACKEND_MODULLERI.md`. Kararlar kullanıcı onayı bekliyor (7c). |
| 2026-11-17 turu Faz 1: demo verisi `database/07_demo_data.sql` (12 aya yayılmış; +50 çalışan, +134 cihaz, +151 talep, +206 zimmet, +93 bakım) | ✅ | `iots_manager_test`'te ROLLBACK'li deneme, sonra `iots_manager`'a COMMIT. Kontroller temiz (değişmez ihlali 0). Trigger'lar kapatılmadı, audit'e yazılmadı. Ayrıntı: `docs/ILERLEME.md` sonu. Faz 1 tamam. |
| 2026-11-17 turu Faz 2: açık/koyu tema (CSS değişkenleri), `/assets/:id` detay sayfası, durum çipleri, talep sekme sayıları, dashboard grafik/garanti sıralaması | ✅ | `npm run build` geçti, `mvn -o clean test` 166/166, ekran görüntüleri `docs/ekran_goruntuleri/faz2/`. Faz 2 tamam. |
| 2026-11-17 turu Faz 3: kod okunabilirliği — çok sayfalı dosyalar ve `ui/kit.jsx` bölündü; `AssetService` sadeleşti (+`AssetValidation`, `AssetSnapshots`); `MaintenanceService` → bakım/arıza/garanti servis olarak 3 servise ayrıldı; dosya başlıkları; yorumlarda Türkçe karakter düzeltmesi | ✅ | `npm run build` geçti, `mvn -o clean test` 166/166, bölünen sayfalar tarayıcıda açıldı. 140+ karakterlik 239 frontend satırı kaldı (Prettier izni bekliyor). Faz 3 tamam. |
| 2026-11-17 turu Faz 4: risk skoru (`/risk`, CTE), departman maliyet analizi (ADMIN), bakım gecikme panelleri, cihaz yaşam döngüsü (UNION ALL), yazdırılabilir zimmet tutanağı; `InsightQueryRepository` + `InsightService` | ✅ | `mvn -o clean test` 169/169 (+3 `InsightIntegrationTest`), `npm run build` geçti, ekran görüntüleri `docs/ekran_goruntuleri/faz4/`. Faz 4 tamam. |
| 2026-11-17 turu Faz 5: `docs/KOD_REHBERI.md` (proje haritası, zimmet isteğinin yolculuğu, özellik→dosya tablosu, sözlük), `docs/SUNUM_NOTLARI.md` (özellik başına ne/neden/SQL/demo/sorular, 15 dk demo akışı, zorunlu senaryo→test eşlemesi) | ✅ | Senaryo→test eşlemesi test dosyalarında arayarak doğrulandı. Tur tamamlandı. |

Hedef klasör yapısı ana dokümandaki gibidir; `CLAUDE.md` proje kökündedir. Frontend adım 1-2 satırlarındaki "EMPLOYEE görünümü denenmedi" notu 2026-11-16'da kapandı (test DB'de canlı denendi).

## 7. Kesinleşen veritabanı kararları (v4)

Önceki "onay bekleyen farklar" çözüldü:

1. **Cihaz durumu saklanır:** `AVAILABLE/ASSIGNED/IN_MAINTENANCE/FAULTY/RETIRED` (kullanıcı kararı). v3'teki `ACTIVE/RETIRED` türetmesi terk edildi. Trigger senkronu + COMMIT'te doğrulanan değişmezler I1-I5 (`VERITABANI_TASARIMI.md` bölüm 5). Hasarlı iade de `AVAILABLE`; `FAULTY` otomatik atanmaz. `RETIRED` sonlu.
2. **Rol:** `roles` tablosu yok; `users.role` CHECK (`ADMIN/IT_STAFF/EMPLOYEE`). `employees.is_it_staff` kaldırıldı; atanabilirlik yalnızca `IT_STAFF` (**kullanıcı kararı, 2026-11-16: ADMIN talep/bakım atayabilir ama atanan olamaz**).
3. Eklenen tablolar: users, suppliers, purchases, 4 spec tablosu, asset_location_history, ticket_comments, fault_records, maintenance_status_history, warranty_service_records, notifications, audit_logs. Bakıma `WAITING` eklendi; bakım türü `PREVENTIVE/CORRECTIVE`.
4. Trigger/view/function zamanlaması Aşama 6'dan öne alındı (vize = veritabanı). K1, K2, IT personeli, M2 artık DB'de korunur.
5. Korunan önceki kararlar: zimmet olay modeli + partial unique index, talep durumu + geçmiş, RESTRICT silme politikası, isimlendirme, e-posta küçük harf CHECK, Kişisel/Ortak/Atanmamış ayrımı. Talep yeniden açılmaz; çalışan zimmeti varken pasife alınamaz.
6. Rol bazlı yetki, satır bazlı görünürlük, "konum yalnızca Admin", "çalışan öncelik belirleyemez", `updated_by_id` doldurma ve audit log yazımı **backend** sorumluluğudur.

## 7a. Kesinleşen kimlik doğrulama kararları (2026-11-15, kullanıcı onaylı)

- Giriş adı `employees.email` (users'ta e-posta/username yok). E-posta `toLowerCase(Locale.ROOT)`.
- JWT: jjwt 0.12.6, `JWT_SECRET` (en az 32 bayt, varsayılansız) ve `JWT_EXPIRATION` (varsayılan 30m) ortam değişkeninden. Token yalnızca `sub=user_id` taşır; kullanıcı **her istekte DB'den** okunur (DISABLED/kilit/pasif çalışan hemen etkili).
- Logout durumsuz: istemci token'ı siler, token kalan süre boyunca geçerli (dokümante edildi).
- `/register`: e-posta ile çalışana eşlenir; her durumda aynı 202 cevabı; hesap EMPLOYEE + PENDING.
- Reddetme = `DISABLED` (REJECTED yok). Onay/ret yalnızca `PATCH /api/v1/users/{id}/status` ile (ayrı /approve, /reject yok).
- Admin'in açtığı hesap: ACTIVE, `must_change_password=true`, approved_by/at = oluşturan Admin.
- `must_change_password=true` iken token yalnızca GET /auth/me, POST /auth/change-password, POST /auth/logout.
- IT_STAFF kullanıcıları yalnızca okur (hassas alan yok); oluşturma/güncelleme/rol/durum yalnızca ADMIN.
- `PUT /api/v1/users/{id}`: bağlı çalışanın ad/soyad/telefon/unvanı (e-posta, departman, aktiflik değişmez). `PUT /api/v1/auth/me`: kullanıcı yalnızca kendi telefonu.
- Kilit: 5 hatalı deneme / 15 dk (`app.security.login.*`), tüm giriş hatalarında aynı genel mesaj.
- **Yalnızca Service'in zorladığı kurallar (DB trigger zorlamaz):** hiç onaylanmamış DISABLED hesap ACTIVE yapılırken işlemi yapan ADMIN approved_by/at olarak yazılır; son aktif ADMIN pasifleştirilemez/rolü düşürülemez.
- Hash aracı API'ye bağlı değil, ayrı komut satırı aracıdır; DB'ye UPDATE kullanıcı onayı olmadan yapılmaz.

## 7b. Çalışan/Departman modülü kararları (2026-11-15)

Kullanıcı "makul varsayımlarla ilerle" dedi. Aşağıdaki kararlar o çerçevede alındı, itiraz edilirse değiştirilir.

- Yetki: yazma yalnızca ADMIN. IT_STAFF tüm çalışan ve departmanları okur. EMPLOYEE yalnızca `GET /employees/{kendi id}` görür, başka id'de 403 alır, listeye erişemez. **EMPLOYEE departman listesini görür** (kişisel veri değil; DTO'da kurumsal sayı yok).
- Aktiflik `PATCH .../{id}/status` `{"active": bool}` ile değişir. Silme endpoint'i yok.
- E-posta yalnızca oluşturmada verilir (`Locale.ROOT` ile küçültülür), sonra değiştirilemez. `EmployeeUpdateRequest`'te alan yok.
- Ad/soyad/telefon/unvan güncellemesinin tek yeri `EmployeeService.applyProfile`. `UserService.update` bunu çağırır.
- "Son aktif ADMIN" kontrolü `LastAdminGuard`'a taşındı. Çalışan pasifleştirme de bu kontrolü kullanır, çünkü trigger hesabı DISABLED yapar.
- **Yalnızca Service'in zorladığı yeni kurallar (DB zorlamaz):** aktif çalışanı olan departman pasife alınamaz; pasif departmana çalışan eklenemez/taşınamaz; pasif departmandaki çalışan aktifleştirilemez; son aktif ADMIN'in çalışan kaydı pasife alınamaz.
- Çalışanı yeniden aktifleştirmek hesabı açmaz (trigger tasarımıyla tutarlı).
- `DatabaseErrorMapper`: DB hatasındaki kısıt veya trigger fonksiyonu adından anlamlı mesaj üretir. Tanınmayan ihlalde eski genel mesaj döner. `uq_users_employee`, `fn_users_guard`, `fn_block_delete` da artık anlamlı mesaj alıyor (önceden genel mesajdı).

## 7c. 2026-11-16 oturumu kararları (kullanıcı "onay beklemeden uygula" dedi; itiraz edilirse değişir)

Ayrıntılı liste `docs/ILERLEME.md` ("Mimari kararlar" ve "Açık sorunlar"). Özet:
- Yazma JPA entity veya `fn_*`; okuma/listeler `repository/query/*QueryRepository` (JdbcTemplate → DTO). DTO'lar modül başına `dto/*Dtos.java`.
- Sayfalama `Pageable` + beyaz liste sıralama (`SqlPaging`), cevap `PageResponse`.
- İş kuralları Java'da tekrar yazılmaz; DB hataları `DatabaseErrorMapper` ile (kısıt/fonksiyon/mesaj/SQLState) Türkçe mesaja ve HTTP koduna çevrilir.
- Audit action eşlemesi (CHECK listesi sabit): konum → UPDATE, devir → ASSIGN (`type=TRANSFER`), teslim onayı → UPDATE, durumlar → STATUS_CHANGE, rol → ROLE_CHANGE, giriş → LOGIN_SUCCESS/LOGIN_FAILED.
- Kategori yazma ADMIN+IT; tedarikçi/satın alma yazma yalnızca ADMIN; maliyet raporu ve son işlemler yalnızca ADMIN; audit log yalnızca ADMIN.
- EMPLOYEE: öncelik gönderirse 403; talebe yalnızca kendine zimmetli cihazı bağlar (**onaylandı**, Aysun, 28.12.2026); fiyat/maliyet/satın alma görmez.
- Yalnızca Service kuralları (DB zorlamaz): RESOLVED→CLOSED'da yeni kapanış notu zorunlu; kapalı talebe yorum yok; emekli cihazın konumu değişmez; kapanmış arıza ve sonuçlanmış garanti servis kaydı değişmez; kategori/tedarikçi adı tekilliği DB gibi büyük/küçük harfe duyarlı.
- Bildirim üretimi her gün 07:00 (`app.notifications.cron`), ADMIN elle tetikleyebilir.

## 8. Bilinen kısıtlar ve doğrulanmamış noktalar

- Kullanıcının makinesinde PostgreSQL 14.18 var (şema 16'da da test edilmişti); `ddl-auto=validate` 14.18'de geçti.
- Audit log: giriş, hesap açma, rol ve hesap durumu artık yazılıyor (2026-11-16). Logout ve parola değişikliği yazılmıyor.
- Gerçek DB'de (`iots_manager`) curl testlerinden kalan kayıtlar var (DEMO-0001 yanlış kategoride, talep #7, 1 zimmet/iade); bkz. `docs/ILERLEME.md`.
- Test DB'de (`iots_manager_test`) rol senaryosu verisi kalıcı (rol.* çalışanları PASİF); testler bundan bağımsız hale getirildi.
- Parola değişince eski token'lar iptal edilmez; eşzamanlı hatalı girişlerde sayaç bir eksik artabilir; parola sıfırlama ve Admin'in kilit açması yok.
- Testler süper kullanıcıyla koşar; uygulama DB rolü (audit için yalnızca INSERT/SELECT) final'de oluşturulacak.
- Teknik özellik satırı varlığı zorunlu değil; bakım iptalinde `FAULTY` bilgisi kaybolabilir; arıza kaydı cihazı otomatik `FAULTY` yapmaz.
- FK/performans indexleri bilerek yok (aday liste `02_indexes.sql`).
- Eşzamanlılık testi elle yapıldı, otomatik dosyada değil. Backup/restore denenmedi.
- Çalışan/departman/kullanıcı uçlarında sunucu tarafı sayfalama yok (arayüzde istemci tarafı); çalışan/departman değişiklikleri audit'e yazılmıyor. Departman adı tekilliği büyük/küçük harfe duyarlı (DB ile aynı). EMPLOYEE başka kayıtta 404 değil 403 alır.

- Demo verisi (`07_demo_data.sql`) bazı "Diğer/Yazılım" taleplerini rastgele bir cihaza bağlıyor; audit_logs'a yazmaz (Dashboard "son işlemler" küçük). Departman maliyet raporu maliyeti cihazın **şu anki** departmanına sayar (varsayım).
- Koyu tema renk değişkenleriyle yapıldı; yazdırma sayfası (`/assignments/:id/form`) temadan bağımsız gri/beyaz renk kullanır.

## 9. Sıradaki adım

2026-11-17 "veri, görünüm, kod okunabilirliği, farklılaştırıcı özellikler" turu tamamlandı (Faz 1-5, `docs/ILERLEME.md` sonu).
1. Kullanıcı arayüzü tarayıcıda dener (ADMIN, IT_STAFF `deniz.kurt@demo.itops.local`, EMPLOYEE `arda.erdem@demo.itops.local`);
   Raporlar › Maliyet sekmesi yalnızca API testiyle doğrulandı, gözle bakılmalı. 7c kararlarını onaylar/düzeltir.
2. Kullanıcının terminalindeki `JWT_SECRET` 8 bayt; backend'i kendisi başlatırken en az 32 karakterlik bir değer tanımlamalı.
3. DEMO-0001 şu an `RETIRED` (eski açık soru kapanmış görünüyor, kullanıcı teyidi bekliyor).
4. İsteğe bağlı: frontend'de 140+ karakterlik ~199 satır (Prettier izni verilirse tek seferde), seçilmeyen özellikler
   (Ctrl+K arama, Kanban, CSV, QR), çalışan/departman audit + sunucu sayfalama, parola sıfırlama ve kilit açma,
   uygulama DB rolü, backup/restore denemesi.
