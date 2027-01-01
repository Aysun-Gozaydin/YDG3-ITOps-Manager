# Prompt Günlüğü

Bu dosya, projeyi geliştirirken yapay zekâya verilen ve somut bir sonuç doğuran önemli prompt'ları kaydeder.
Prompt'lar konuşmadaki ilk hallerinden daha düzgün ve eksiksiz biçimde yeniden yazılmıştır. Her kayıt, Aysun onayladıktan sonra eklenir.

Kayıt biçimi:

- **Önceki durum:** prompt verilmeden önce proje ne haldeydi?
- **Amaç:** prompt neden verildi, neyi düzeltmesi beklendi?
- **Prompt:** düzenlenmiş metin.
- **Sonuç:** projede ne değişti, nasıl doğrulandı?

---

## 1. Gereksinim analizi ve test seviyelerini ayırma (22.12.2026)

**Önceki durum:** ITOps Manager uygulaması ve testleri hazırdı, ancak birim ve entegrasyon testleri tek komutla birlikte çalışıyordu. CI/CD pipeline'ı, Selenium testi, AI Agent ve deploy yoktu.

**Amaç:** Hocanın gereksinimleriyle mevcut proje arasındaki eksikleri görmek ve projeyi küçük adımlarla ilerletmek.

**Prompt:**

> Hocanın proje duyurusundaki gereksinimleri mevcut projeyle karşılaştır, eksikleri çıkar ve küçük commit'lerle ilerleyen bir plan hazırla. Projenin asıl kısmı testler; test kısımlarını ders konularıyla ilişkilendirerek, benim anlatabileceğim şekilde açıkla.

**Sonuç:** `docs/YDG_KONTROL_LISTESI.md` oluşturuldu. `mvn clean test` birim testlerini, `mvn clean verify` önce birim sonra entegrasyon testlerini çalıştıracak şekilde ayrıldı. Parola kuralı için `PasswordPolicyTest` yazıldı. `mvn clean test` çıktısı: 115 test, hata yok. `mvn clean verify` henüz denenmedi.

---

## 2. Jenkins pipeline'ını kurma (25.12.2026)

**Önceki durum:** 24 birim ve 6 entegrasyon testi vardı, ama yalnızca elle `mvn` komutuyla çalışıyordu. Uygulama Docker'da çalışmıyordu.

**Amaç:** Her push'ta testlerin kendiliğinden çalışmasını ve uygulamanın her seferinde temiz bir ortamda açılmasını sağlamak.

**Prompt:**

> Jenkins için Checkout, Build ve Unit Test aşamalarını içeren kısa bir Jenkinsfile hazırla; push'ta kendiliğinden başlasın ve proje Java 25 ile derlensin. Ardından veritabanı, API ve web servislerini docker compose ile ayağa kaldır ve pipeline'a Run ile Integration Test aşamalarını ekle. Testlerin Docker'daki veritabanına bağlandığını kanıtla. Parolalar repoya yazılmasın, Jenkins Credentials'tan gelsin.

**Sonuç:** Pipeline beş aşamalı oldu: Checkout, Build, Unit Test, Run, Integration Test. #2 numaralı build push'tan sonra kendiliğinden başladı. #4'te 30 testin hepsi geçti ve konsoldaki `Database version: 16.13` satırı testlerin Docker'daki PostgreSQL'e bağlandığını gösterdi.

---

## 3. Hata denemesi: bozuk kodda pipeline'ın durması (25.12.2026)

**Önceki durum:** Jenkins pipeline'ı beş aşamalıydı ve main dalında 30 testin hepsi geçiyordu. Ancak bir aşama başarısız olduğunda sonraki aşamaların atlandığı ve başarısız testlerin raporlandığı henüz hiç görülmemişti.

**Amaç:** Duyurudaki "başarısız sonuçların raporlanması" ve "hata olursa pipeline'ın durması" maddelerini, kasıtlı olarak bozulmuş kodla kanıtlamak. main dalı bozulmayacaktı.

**Prompt:**

> main'e dokunmadan, ayrı bir `hata-denemesi` dalında parola kuralına bilerek bir sınır hatası koy: `PasswordPolicy`'deki `<` işaretini `<=` yap. Bu dalı Jenkins'te ayrı bir işle (`ydg-hata-denemesi`) çalıştır. Hangi aşamanın kaldığını, hangi aşamaların atlandığını ve Test Result'ta hangi testlerin kaldığını göster.

**Sonuç:** `hata-denemesi` dalında tek satırlık değişiklik yapıldı (commit `00d5023`, main'e alınmadı). `ydg-hata-denemesi` #1'de Checkout ve Build geçti, Unit Test kaldı, Run ve Integration Test atlandı. 24 testten 2'si kaldı, ikisi de `PasswordPolicyTest`'te: 8 karakterlik parola (alt sınır) ve 8 boşluk. Sınır değer analizi testleri tam sınırdaki hatayı yakaladı; pipeline hatalı kodu sonraki aşamalara geçirmedi.

---

## 4. Testleri sistemin en önemli işlerine yöneltme (25.12.2026)

**Önceki durum:** Yalnızca giriş, zimmet ve talep için API testleri vardı (3 dosya, 6 entegrasyon testi). Tarayıcıyla yapılan hiçbir test yoktu.

**Amaç:** Hocanın derste söylediği gibi testleri sistemin en önemli işlerine yöneltmek. Bankada para transferi ve sonrasında bakiyenin değişmesi nasıl sınanıyorsa, burada da zimmet, iade, devir ve yetki sınanmalıydı.

**Prompt:**

> Test önceliklerini belirle: 1) zimmet, iade, devir ve yetki; 2) destek talebi, giriş ve hesap güvenliği; 3) garanti ve departman. Mevcut testlerin hiçbirini silme; hangi testin hangi önceliği karşıladığını kontrol listesinde bir tabloyla göster. Eksikleri sırayla tamamla: zimmet API testine iade ve devir senaryolarını ekle; çalışanın başkasının cihazını göremediğini ve zimmet yapamadığını sınayan bir yetki testi yaz. Ardından Selenium ile Docker'daki tarayıcıda iki E2E testi yaz: giriş ve zimmet akışı (BT zimmetler, çalışan cihazı kendi listesinde görür). Beklemeler WebDriverWait ile olsun, test kalırsa ekran görüntüsü kaydedilsin, seçiciler görünüm sınıflarına bağlı olmasın. Canlı izleyebilmem için yavaş izleme modu ekle.

**Sonuç:**

- `AssignmentApiTest`'e K3 (iade edilen cihaz `AVAILABLE` olur, aktif zimmeti kalmaz) ve K4 (devirde cihaz A'dan B'ye geçer: A'nın aktif zimmeti 0, B'nin 1, toplam 1) eklendi.
- Yeni `AccessApiTest`: çalışan kendi cihazını görür (200); başkasının cihazında 403 alır ve reddi Service yapar; zimmet denemesinde 403 alır, reddi Spring Security yapar ve zimmet oluşmaz.
- Selenium testleri `LoginE2ETest` (2 senaryo) ve `AssignmentE2ETest` (1 senaryo) yazıldı. Tarayıcı Docker'da (`selenium/standalone-chromium`) çalışıyor; noVNC ile izlenebiliyor, yavaş mod `E2E_SLOW_MS` ile açılıyor. Seçiciler için frontend'e 6 `data-testid` eklendi.
- `mvn clean verify`: 24 birim ve 11 entegrasyon testi (4 dosya) geçti; entegrasyon testleri Docker'daki PostgreSQL 16'da da geçti. E2E testleri yerelde 3/3 geçti, normal ve yavaş modda. E2E aşaması henüz Jenkins'te yok.

---

## 5. E2E testlerini Jenkins'e bağlama (26.12.2026)

**Önceki durum:** Üç Selenium testi (`LoginE2ETest`, `AssignmentE2ETest`, `TicketE2ETest`) yalnızca yerelde çalışıyordu; Jenkins hattı Integration Test'te bitiyordu.

**Amaç:** Hocanın tahtasındaki E2E Test aşamasını hatta eklemek; test kalırsa nedenini Jenkins'te görebilmek.

**Prompt:**

> Jenkinsfile'a Integration Test'ten sonra "E2E Test" aşamasını ekle. `E2E_PASSWORD` Jenkins Credentials'taki `ydg-e2e-password`'dan gelsin, yavaş mod tanımlanmasın. Test kalsa da junit raporu `target/e2e-reports`'tan yayımlansın; test kalırsa ekran görüntüleri artifact olarak saklansın, görüntü yoksa bu adım hata vermesin. Komutu Jenkins'tekine benzer boş bir ortamda yerelde dene.

**Sonuç:** Aşama eklendi (`junit` her durumda; `archiveArtifacts` yalnızca `unsuccessful` durumda, `allowEmptyArchive: true`). Temiz klonda `env -i` ile iki deneme yapıldı: geçen durumda 4/4 ve çıkış kodu 0; bilerek bozulan adreste (`APP_URL=http://web:9`) çıkış kodu 1, 3 rapor ve 4 ekran görüntüsü oluştu. Jenkins'te 6 aşama yeşil geçti, Test Result'ta 39 test: 24 birim, 11 entegrasyon, 4 E2E.

---

## 6. Ara sıra kalan E2E testini düzeltme (27.12.2026)

**Önceki durum:** Jenkins #24'te `TicketE2ETest.k1` `NoSuchElementException` ile kaldı (`E2ETestBase.type:97`, `ticket-search`), bu yüzden AI Agent Test aşaması atlandı. `click()` öğeyi bekliyordu, `type()` beklemeden `findElement` yapıyordu.

**Amaç:** Nedeni doğrulamak ve testi sürenin şansına bırakmadan düzeltmek.

**Prompt:**

> Önce #24'ün ekran görüntüsüne bak ve nedenin bu olduğunu doğrula; farklı bir neden görürsen düzeltmeden söyle. Doğruysa `type()` de öğe görünür olana kadar WebDriverWait ile beklesin. Thread.sleep, otomatik tekrar deneme ya da süreyi uzatma ekleme. Diğer E2E testlerinde aynı türden beklemesiz arama var mı, kontrol et. Hatayı bilerek üret: eski `type()` kalsın, yeni geçsin; deneme kodu projede kalmasın. Sonra E2E testlerini art arda 10 kez çalıştır.

**Sonuç:** Hatadan sonra çekilen ekran görüntüsünde arama kutusu sayfada görünüyordu: öğe vardı, yalnızca geç gelmişti (sayfalar lazy yükleniyor). `type()` artık `visibilityOfElementLocated` ile bekliyor; `login()`'deki aynı türden beklemesiz `findElement(SUBMIT)` da `elementToBeClickable` ile bekliyor. Geçici klondaki denemede kutu JavaScript ile 2 sn geç getirildi: eski `type()` aynı hatayla kaldı (`E2ETestBase.type:97 » NoSuchElement`), yenisi geçti. Ana projede E2E testleri art arda 10 kez çalıştı: 10/10 geçti (her turda 4 test).

---

## 7. AI ajanının yakaladığı eksik testi yazma (27.12.2026)

**Önceki durum:** Jenkins #25'te AI Agent Test yalnızca Kural 4 ile kaldı: `TicketService.create` hiç test edilmemişti (satır 0/20, dal 0/18). Rapor: `docs/ajan-raporlari/build-25.md`.

**Amaç:** Eksik testi gereksinimden yazmak; modelin önerilerini kodla ve gereksinimle doğrulayıp yalnızca doğru olanları kullanmak.

**Prompt:**

> Yeni sınıf TicketCreateApiTest, karar tablosuyla 4 test: K1 çalışan, öncelik yok, kendi cihazı → 201, DB'de talep eden kendisi, cihaz bağlı, öncelik MEDIUM; K2 çalışan, öncelik HIGH → 403 ve öncelik mesajı, talep oluşmaz; K3 çalışan, başkasına zimmetli cihaz → 403 ve cihaz mesajı, talep oluşmaz; K4 BT, öncelik HIGH, cihazsız → 201, DB'de HIGH ve asset_id boş. Beklenen sonuçlar gereksinimden gelsin; MEDIUM'un yazılı kaynağını bul. Ret testlerinde mesajı da kontrol et. Dal sayısını yükseltmek için ek test yazma. Geçici klonda öncelik ve cihaz kontrollerini sırayla kaldır.

**AI'ın 5 senaryosu (#25) ve ne yapıldığı** (kodla kontrol edildi):

1. *Cihaz yoksa "Cihaz bulunamadı"*: koda göre doğru (400). Ayrıca test edilmedi: gereksinim bu durumda ne olacağını söylemiyor; beklenen değer yalnızca koddan gelirdi.
2. *Cihaz kullanıcıya ait değilse "Talebe yalnızca size zimmetli…"*: doğru, ama yalnızca çalışan için; senaryo rolü belirtmiyor, BT için yanlış olurdu. Gereksinimle doğrulandı, rol eklenerek K3'te kullanıldı.
3. *`isEmployee() == false` ve öncelik verilmişse hata*: koşul ters; kod `isEmployee()` true iken reddeder. Kullanılmadı; doğru koşulu K2 sınıyor.
4. *Cihaz belirtilmezse cihaz kontrolü yapılmaz, talep oluşur*: doğru. K4'teki cihazsız talepte kullanıldı.
5. *Bütün alanlar doluysa talep oluşur ve alanlar doğru doldurulur*: belirsiz (kullanıcı çalışansa öncelik dolu olunca 403 olur; beklenen değer yok). Ayrıca test edilmedi; oluşma ve gereksinimdeki alanlar K1 ve K4'te kontrol ediliyor.

**Sonuç:** 4/4 geçti; ret testlerinde Service'in mesajları kontrol edildi (Spring Security'nin 403 mesajı farklı). MEDIUM'un gereksinim belgesinde yazılı kaynağı yok; testte kaynak olarak veritabanı tasarımı (`database/01_schema.sql`, `DEFAULT 'MEDIUM'`) yazıldı (Aysun'un kararı). Geçici klonda öncelik kontrolü kaldırılınca K2, cihaz kontrolü kaldırılınca K3 kaldı (`expected: <403> but was: <201>`). `mvn clean verify`: 24 birim, 15 entegrasyon. `--update-baseline`: yalnızca `TicketService.create` 0/18 → 14/18, düşen değer yok. Ajan yerelde 4 kuralı da geçti.

---

## 8. AI ajanının gereksinimden senaryo üretip denemesi (28.12.2026)

**Önceki durum:** Ajanın 6a kısmı Jenkins'te çalışıyordu: silinen testi (#27, Kural 1) ve testsiz yeni metodu (#29, Kural 2) yakaladı. Ancak duyurudaki "gereksinimden senaryo oluşturma, uygulamada çalıştırma, beklenmeyen davranışı bulma" maddeleri yoktu.

**Amaç:** Modelin gereksinimden senaryo üretmesi ve bunların çalışan API'de denenmesi; modelin yanılmasının hattı yanlış yere durdurmaması; gerçek bir hatayı yakalayıp yakalamadığının ölçülmesi.

**Prompt:**

> 6b'yi yaz: ajan zimmet, talep ve yetki gereksinimlerinden senaryo üretsin, `localhost:18080`'deki uygulamada denesin. Model kaynak kod görmesin; serbest kod veya URL yazmasın, sabit işlem ve rol listesinden seçip JSON üretsin. Geçersiz senaryo çalıştırılmasın, nedeni raporda yazsın. Her gereksinim cümlesinin kaynağını göster. Yalnızca 400, 403 ve 409 RED sayılsın; 401 ve 404 "beklenmeyen cevap, insan kontrol etmeli" olsun. Uyuşmazlık hattı durdurmasın, 5xx durdursun. Yalnızca Python standart kütüphanesi. Geçici klonda hataları tek tek açıp yakalanıp yakalanmadığını göster; bunu Jenkins boşken yap, sonra ana uygulamayı geri aç. Sonuca göre prompt'u ayarlama. Denenmeyen rol ve durumları da raporda bilgi olarak listele.

**Sonuç:** `ai-agent/scenarios.py` yazıldı. İlk sürüm (gereksinim başına çağrı) 4 hatadan 1'ini yakaladı. Çağrı işlem başına yapılınca, biri önceden seçilmiş yeni hata olmak üzere 5 hatadan 4'ü yakalandı. Bedeli: sağlam uygulamada 3 yanlış alarm; üçü de modelin yanlış beklentisi. Öncelik kontrolünün kaldırılması yakalanmadı, çünkü model kuralı ters anladı; bu kuralı `TicketCreateApiTest` K2 koruyor. BT rolü hiç denenmedi (63 birleşimden 17'si denendi), rapor bunu yazıyor. Ayrıntı: `docs/AI_AJANI_KARARLARI.md`, "6b" bölümü. Ardından Jenkinsfile'daki "AI Agent Test" aşamasına 6a'dan sonraki adım olarak eklendi.

---

## 9. AI ajanının build'i özetlemesi ve logları incelemesi (29.12.2026)

**Önceki durum:** 6a ve 6b çalışıyordu, ancak duyurudaki "sonuçları analiz edip rapor üretme" ve "hatada logları inceleyip olası nedeni değerlendirme" maddeleri yoktu. Kırmızı bir build'in nedeni Jenkins günlüğünden elle aranıyordu.

**Amaç:** Her build'den sonra ne olduğunu tek raporda anlatmak; kesin bilgi ile modelin tahminini ayırmak; modelin tahmininin ne kadar güvenilir olduğunu gerçek kayıtlarla ölçmek.

**Prompt:**

> 6c'yi yaz (`ai-agent/build_report.py`, yalnızca Python standart kütüphanesi). Kalan ve atlanan aşamaları, kalan testleri ve hata satırlarını Python, Jenkins'in diskteki kaydından çıkarsın. Parola ve token'lar raporda görünmesin. Model yalnızca bu kısa özeti görsün, tek çağrıda olası nedeni ve ilk bakılacak yeri yazsın; cevap "doğrulanmadı" başlığında dursun. Yeşil build'de model çağrılmasın. Gerçek kayıtlarla kanıtla: #24, `ydg-hata-denemesi` #1, #15, #32; docker günlüğü için geçici klonda gerçek bir 500 hatası. Beklenen nedenleri modelden önce yaz, cevapları doğru / kısmen / yanlış diye puanla, sonuca göre prompt'u ayarlama. Sonra Jenkinsfile'ın en sonuna `post { always }` olarak ekle: build sonucunu asla değiştirmesin, süre sınırı olsun, rapor build'e eklensin.

**Sonuç:** Python'un çıkardığı bilgi beş kayıtta da doğru. Modelin dört yorumundan ikisi doğru (#15, klondaki 500), biri kısmen doğru (hata denemesi #1), biri yanlış (#24: öğenin geç geldiğini anlamadı, ortam ayarı dedi). Prompt değiştirilmedi. Jenkinsfile bloğu önce geçici bir Jenkins'te denendi ve plandaki `timeout` adımının `catchError` içinde bile yeşil build'i ABORTED yaptığı görüldü; süre sınırı betiğin içine alındı. Ayrıntı: `docs/AI_AJANI_KARARLARI.md`, "6c" bölümü.

---

## 10. Canlı ortama otomatik dağıtım ve geri dönüş (29.12.2026)

**Önceki durum:** Hat AI Agent Test'te bitiyordu. Duyurudaki "paketleme, dağıtım ve dağıtımın doğrulanması" maddeleri yoktu.

**Amaç:** Testten geçen sürümü, test ortamından ayrı ve verisi kalıcı bir ortama kendiliğinden kurmak; bozuk sürüm çıkarsa önceki sürüme dönmek.

**Prompt:**

> Önce yalnızca planı hazırla, kod yazma; kararları seçenekli sor. AI Agent Test'ten sonra "Deploy" aşaması olsun, önceki bir aşama kalırsa çalışmasın. Test ortamından ayrı bir canlı ortam kur: ayrı compose projesi, ayrı port, kalıcı veritabanı; test ortamının `down -v` komutu canlı veriyi silemesin. Testlerden geçen imajın aynısı dağıtılsın, yeniden derlenmesin. Dağıtımdan sonra sağlık adresini, web sayfasını ve çalışan sürümü doğrula; kalırsa önceki sürüme dön ve aşamayı kırmızı yap. Canlıda test hesapları olmasın. 8 GB bellekte iki ortamın birlikte çalıştığını ölç. Kanıtla: iki başarılı dağıtım, test token'ının canlıda 401 alması, kırmızı build'de Deploy'un atlanması, bozuk sürümde geri dönüş. Denemeleri `git revert` ile geri al.

**Sonuç:** `docker-compose.canli.yml` ve `docker/canli/deploy.sh` yazıldı, önce ayrı bir deneme ortamında sınandı. Jenkins'te #37 ve #38 yeşil; #39'da test silinince Deploy atlandı; #41'de testlerden geçen ama canlıda çalışmayan sürüm yakalandı ve önceki sürüme dönüldü. Ayrıntı: `docs/DEPLOY_KARARLARI.md`.

---

## 11. README, sunum belgesi ve duyuru maddelerinin yeniden kontrolü (30.12.2026)

**Önceki durum:** Hattın sekiz aşaması çalışıyordu. README hâlâ eski dersin veritabanı projesini anlatıyordu ("166 otomatik test"), sunum notlarındaki test eşlemesi silinmiş testlere aitti. Kontrol listesinde 26 maddenin hepsi "Var" görünüyordu.

**Amaç:** Projeyi ilk kez gören birinin README'den anlayabilmesi, sunumun adım adım hazır olması ve kontrol listesinin yalnızca kanıtı güçlü olan maddelere "Var" demesi.

**Prompt:**

> Uygulama, test, Jenkinsfile ve ajan koduna dokunmadan belgeleri yaz. README'yi YDG projesine göre en çok iki ekran olacak şekilde yenile: amaç, hattın şeması, test sayıları ve komutları, AI ajanının parçaları ve sınırları, Docker, adresler, belgelere bağlantılar. `docs/YDG_SUNUM.md` yaz: açılış sırası, 10-12 dakikalık demo akışı, "şu testi sil" ve "yeni metot ekle" istekleri için hazır adımlar ve geri alma komutları, yedek plan, 20 olası soru ve dosya adıyla kısa cevapları. Her sayıyı ve komutu kodla ve Jenkins kaydıyla doğrula. Duyurudaki 26 maddeyi yeniden kontrol et; kanıtı zayıf olanı "Var" bırakma.

**Sonuç:** README yenilendi, `docs/YDG_SUNUM.md` yazıldı. Test komutları çalıştırıldı (24 birim, 15 entegrasyon, 4 E2E geçti); iki istek ve geri alma komutları geçici klonda denendi. 26 maddenin 24'ü "Var" kaldı, 2'si "Kısmen" yapıldı: entegrasyon hatalarının tespiti ve AI ajanının beklenmeyen davranışı bulması. İkisi de bilerek bozulmuş kodla yalnızca geçici klonda görülmüştü, Jenkins'te görülmemişti.

---

## 12. Zayıf iki kanıtı Jenkins'te güçlendirme (30.12.2026)

**Önceki durum:** Duyurudaki 26 maddenin ikisi "Kısmen" idi: entegrasyon hatalarının tespiti ve AI ajanının beklenmeyen davranışı bulması yalnızca geçici klonda görülmüştü.

**Amaç:** İki maddeyi, canlı ortamı ve main dalını riske atmadan, bilerek bozulmuş kodla Jenkins'te kanıtlamak.

**Prompt:**

> main'e dokunmadan iki ayrı dalda dene. Deneme A: `TicketService.create`'teki öncelik kontrolünü kaldır; beklenen: Integration Test K2 ile kırmızı, sonrakiler atlanır. Deneme B: cihaz konumu ekleme ucunu 500 verecek biçimde boz; beklenen: ilk 6 aşama geçer, AI Agent Test 6b yüzünden kırmızı olur. Beklenen çıkmazsa ayar yapma, olduğu gibi yaz. Bu dallar canlıya dağıtım yapamasın: bunu denemeden önce garantiye al ve göster, bitince canlının değişmediğini kanıtla. Yalnızca ana iş boşken sırayla çalıştır; dalları ve işleri silme. Raporları depoya ekle, belgeleri güncelle.

**Sonuç:** İki deneme de ilk çalıştırmada beklendiği gibi çıktı. `ydg-deneme-a` #1'de K2 kaldı (403 yerine 201). `ydg-deneme-b` #1'de 43 test geçti, 6b iki senaryoda 500'ü yakaladı. İki dalda da Deploy hem Jenkinsfile'da hem `deploy.sh`'de kapatıldı; canlı `build-45-2546931` sürümünde kaldı, konteynerleri yeniden başlamadı. 26 maddenin hepsi "Var" oldu. Raporlar: `docs/ajan-raporlari/deneme-a-ozet.md`, `deneme-b-ozet.md`, `build-29-rapor.md`.

---

## 13. ngrok ile GitHub webhook (30.12.2026)

**Önceki durum:** Build'i yalnızca Poll SCM başlatıyordu: Jenkins her dakika GitHub'a bakıyordu. GitHub, bilgisayardaki Jenkins'e haber veremiyordu.

**Amaç:** Push'tan hemen sonra build başlatmak, ama Jenkins'i internete açmamak ve tünel kapalıyken de hattın çalışmasını sağlamak.

**Prompt:**

> Önce yalnızca planı göster, kararları seçenekli sor. ngrok ile GitHub webhook kur: build'in webhook ile mi Poll SCM ile mi başladığı konsoldan anlaşılsın. ngrok yalnızca `/github-webhook/` yolunu açsın. İstek secret ile doğrulansın; yanlış imzanın build başlatmadığını kanıtla. Tünel kapalıyken Poll SCM yedek olsun, tek push iki build başlatmasın. Tünel tek komutla açılıp kapansın. Adresin ücretsiz planda sabit kalıp kalmadığını güncel belgeden kontrol et. Token ve secret'ı ben gireceğim; ekrana, dosyaya, commit'e veya terminal geçmişine yazılmasın.

**Sonuç:** Jenkinsfile'a `githubPush()` eklendi, Poll SCM 5 dakikaya çıkarıldı. `ngrok/tunel.sh ac | kapat | durum` yazıldı. #48'i webhook push'tan 12 saniye sonra, #49'u tünel kapalıyken Poll SCM başlattı; ikisinde de tek push tek build oldu. Denemede, secret tanımlı değilken Jenkins'in yanlış imzayı kabul ettiği görüldü; betik bunu her açılışta sınıyor ve reddedilmiyorsa tüneli açmıyor. Kanıt tablosu: `docs/YDG_KONTROL_LISTESI.md`, "Sıradaki işler" 7. madde.

---

## 14. E2E testlerini gerçek Chrome'da izleme modu (01.01.2027)

**Önceki durum:** Selenium testleri yalnızca Docker'daki Chromium'da çalışıyordu ve noVNC sayfasından izleniyordu.

**Amaç:** Aynı testleri sunumda Mac'teki gerçek Chrome penceresinde gösterebilmek, Jenkins'in çalışmasını değiştirmemek.

**Prompt:**

> E2E testlerine "Mac'teki gerçek Chrome" modu ekle; yeni test yazma, senaryoları ve beklentileri değiştirme. `E2E_BROWSER=local` verilince kurulu Google Chrome görünür pencereyle açılsın, site `http://localhost:15173` olsun; verilmezse her şey aynı kalsın. Headless kullanma. Kişisel Chrome profilime dokunma, geçici profil kullan. `E2E_SLOW_MS` bu modda da çalışsın. Jenkinsfile'a dokunma. Tek satırlık komutu README'ye ve sunum belgesine yaz; "Runner nedir, neden Jenkins?" ve "Selenium gerçek tarayıcıda mı çalışıyor?" sorularını ekle. İki modda da 4/4 geçtiğini göster.

**Sonuç:** Yalnızca `E2ETestBase` değişti. Docker modunda 4/4, local modda yavaş ve hızlı 4/4 geçti. İlk yavaş denemede 1 test kaldı: ekran görüntüsünde, o sırada klavyeden yazılanların e-posta kutusuna karıştığı görüldü. Test değiştirilmedi, uyarı belgelere yazıldı.

---

## 15. Sunum öncesi CI/CD ve test denetimi (01.01.2027)

**Önceki durum:** Hat #51'de yeşildi, 26 maddenin hepsi "Var" yazıyordu. Her şey kapalıyken açılış, art arda çalıştırma ve testlerin gerçekten hata yakalayıp yakalamadığı topluca denenmemişti.

**Amaç:** Sunumda çıkabilecek sorunları önceden bulmak ve belgelerdeki iddiaları bağımsız bir gözle sınamak.

**Prompt:**

> Projeyi ilk kez gören titiz bir CI/CD ve test denetçisi gibi çalış; belgelere güvenme, her iddiayı dene. Her şey kapalıyken sunum belgesindeki adımları uygula ve süreyi ölç. Hattı kod değiştirmeden 5 kez, gerçek Chrome modunu 3 yavaş ve 3 hızlı çalıştır. Önceki Chrome hatasının nedenini kanıtla. Tetiklemeyi, hata kapılarını, Jenkinsfile'ı, dayanıklılığı, güvenliği, testlerin kalitesini, canlı ortamı ve 26 maddeyi kontrol et. Bulguları Kritik, Orta, Küçük diye sırala. Küçük ve güvenli olanları ayrı commit'lerle düzelt; mimariyi, test beklentisini veya ajan kuralını değiştiren ya da bir şey silen işleri önce sor. Testi zayıflatma, otomatik tekrar ekleme, volume silme. Sonra hattı 2 kez daha çalıştır ve raporu yaz.

**Sonuç:** Kritik bulgu çıkmadı. 5 build ve 6 Chrome turu geçti. Jenkins'in oturuma bağlı açılması, süre sınırı olmayan altı aşama ve Kural 2'nin bir kaçağı düzeltildi; üç eski deneme işi devre dışı bırakıldı. Chrome hatasının nedeninin klavye girişi olduğu kanıtlandı. Ayrıntı: `docs/CI_CD_DENETIMI.md`.

---

## 16. Pasif hesap testi, gerçekçi adlar ve son kontrol (01.01.2027)

**Önceki durum:** Pasif hesabın giremediğini sınayan test yoktu. Arayüzde "E2E Çalışan", "AI-… senaryo" gibi test kayıtları ve `v_open_tickets` gibi veritabanı adları görünüyordu. Canlı ortam neredeyse boştu.

**Amaç:** Son test boşluğunu kapatmak, sunumda gerçek bir kurum sitesi göstermek ve her şeyi baştan sona bir kez daha denemek.

**Prompt:**

> Üç işi sırayla yap. A) Tek birim testi: DISABLED hesap doğru parolayla bile giremez; ret nedenini de kontrol et. Kontrolü klonda kaldırıp yalnızca bu testin kaldığını göster. B) Test hesaplarına ve Selenium ile ajanın oluşturduğu kayıtlara gerçekçi adlar ver; benzersizlik ve arama bozulmasın, beklentiler ve ajan kuralları değişmesin. Bütün sayfaları üç rolle gezip görünen "demo, test, E2E, AI" ifadelerini düzelt. Canlıya başlangıç verisini bana seçenekli sor, onaysız yazma. C) Üç rolle ana işlemleri, iki temayı, 44 testi, gerçek Chrome'u, art arda 3 yeşil build'i ve klonda "test sil", "metot ekle" denemelerini kontrol et. Belgeleri güncelle, geçmiş build kayıtlarını değiştirme.

**Sonuç:** `LoginLockTest` G6 eklendi, toplam 44 test oldu. 28 işlemin hepsi geçti. Gezide çıkış isteğinin 401 aldığı ve üç görsel kusur bulundu, düzeltildi. Canlı verisi önce geçici kopyada denendi: talebi işleme almak aktif bir BT hesabı istediği için talepler açık veya kapalı bırakıldı. Ayrıntı: `docs/YDG_KONTROL_LISTESI.md`, "Sıradaki işler" 8. madde.
