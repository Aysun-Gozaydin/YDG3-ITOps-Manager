# YDG Sunumu

Sayılar 01.01.2027'de kodla ve Jenkins kayıtlarıyla yeniden karşılaştırıldı (`docs/CI_CD_DENETIMI.md`). #59'a kadar olan build'lerde 43 test vardır; #60'tan beri 44.
Sunumdan önce Jenkins'teki en son yeşil build'e bak; aşağıda "son yeşil build" denince onu aç.

## 1. Sunum öncesi açılış

Sırayla, sunumdan en az 20 dakika önce:

| # | İş | Komut | Hazır olduğu nasıl anlaşılır? |
|---|---|---|---|
| 1 | Mac uyumasın (ayrı terminal, açık kalsın). Şarj takılı, kapak açık dursun: kapak kapanınca `caffeinate` uykuyu önlemez | `caffeinate -di` | Terminal bekler |
| 2 | Docker Desktop | `open -a Docker` | `docker ps` hata vermez. Canlı ortam kendiliğinden açılır |
| 3 | Ollama | `brew services start ollama` | `ollama list` içinde `qwen3:4b-instruct` var |
| 4 | Test ortamı (proje klasöründe) | `docker compose up -d --wait` | http://localhost:15173 açılır |
| 5 | Jenkins (terminal kapansa da çalışır; günlüğü `~/Library/Logs/ydg-jenkins.log`) | `nohup jenkins-lts --httpListenAddress=127.0.0.1 --httpPort=8081 > ~/Library/Logs/ydg-jenkins.log 2>&1 &` | http://localhost:8081 açılır |
| 6 | Jenkins'e giriş yap, `ydg-itops-manager` işinde **Build Now** | | Build yeşil biter (yaklaşık 3 dakika) |
| 7 | Depo temiz ve güncel | `git status` ve `git pull` | "nothing to commit" |
| 8 | Webhook tünelini aç (Jenkins'ten sonra, sunumdan hemen önce) | `ngrok/tunel.sh ac` | "Tünel açık" yazar |
| 9 | **Sunum bitince** tüneli kapat | `ngrok/tunel.sh kapat` | "Tünel kapalı" yazar |

- Docker, Jenkins'ten önce açılır. Docker kapalıyken başlayan build, Run aşamasında kalır (#15'te oldu).
- Jenkins'i Claude Code oturumunun içinden açma: oturum kapanınca o da kapanabilir. Kapatmak için: `pkill -f jenkins.war`.
- Adım 2-5 01.01.2027'de her şey kapalıyken denendi: 25 saniye (Build Now hariç).
- 8 GB bellek dar. Android Studio, emülatör, Spotify ve başka projelerin konteynerleri kapalı olsun. Model çalışırken takas alanı 5 GB'a çıktı.
- Tünel yalnızca GitHub webhook'unun yolunu açar; Jenkins'in öteki sayfaları dışarıdan 404 verir. Betik, Jenkins yanlış imzayı reddetmiyorsa tüneli açmaz.
- Tünel açılmazsa sorun değil: Jenkins 5 dakikada bir GitHub'a kendisi bakar, ya da **Build Now** denir.
- İnternet gerekir: Jenkins kodu GitHub'dan çeker.
- `.env` dosyasını ve Jenkins Credentials sayfasını ekranda açma.

**Önceden açılacak sekmeler**

1. Jenkins işi: http://localhost:8081/job/ydg-itops-manager/
2. Son yeşil build'in sayfası (aşamalar, Test Result, ekli raporlar)
3. Tarayıcı izleme: http://localhost:17900/?autoconnect=1&resize=scale
4. Test sitesi: http://localhost:15173. Hesaplar (`@itops.local`): `serkan.aydemir` Admin, `derya.kocak` BT, `emre.yalcin` çalışan; parolaları `.env`'deki `E2E_PASSWORD`. Sunumdan önce giriş yapılmış olsun, `.env` ekranda açılmasın
5. Canlı site: http://localhost:25173. Yalnızca yönetici hesabı (`admin@itops.local`) var; cihaz, zimmet ve talepler başlangıç verisidir (`docs/DEPLOY_KARARLARI.md`)
6. GitHub commit sayfası: https://github.com/Aysun-Gozaydin/YDG3-ITOps-Manager/commits/main

## 2. Demo akışı (yaklaşık 11 dakika)

Bir build yaklaşık 3 dakika sürer, tünel açıkken push'tan hemen sonra başlar (tünel kapalıysa en çok 5 dakika sonra; beklememek için **Build Now**). Bu yüzden değişiklik erken push edilir; build çalışırken anlatmaya devam edilir.

| Dakika | Ne gösteriyorum? | Ne söylüyorum? |
|---|---|---|
| 0-1 | Test sitesi (15173) | "Uygulama kurumun cihazlarını, zimmetlerini ve destek taleplerini yönetiyor. Projenin asıl konusu ise bu uygulamanın her push'ta otomatik test edilip yayımlanması." |
| 1-2 | Son yeşil build'in aşamaları | "Sekiz aşama var. Biri kalırsa sonrakiler çalışmaz. Testten geçmeyen kod canlıya çıkmaz." |
| 2-3 | **Hocanın isteği:** test silinir, commit ve push yapılır (bölüm 3A) | "Testi sildim. GitHub, Jenkins'e webhook ile haber verdi; konsolun ilk satırında `Started by GitHub push by …` yazıyor. Kalan testlerin hepsi geçecek. Bunu testler değil, AI ajanı yakalayacak." |
| 3-5 | `LoginLockTest`, `AssignmentApiTest`, sonra tarayıcı izleme (17900) | "25 birim, 15 entegrasyon, 4 E2E testim var. Birim testi tek kuralı, entegrasyon testi API ile veritabanını, E2E testi kullanıcının yaptığı işi sınıyor." E2E başlayınca: "Şu anda tarayıcıyı Selenium kullanıyor." |
| 5-7 | Son yeşil build'in `ai-agent-senaryolar.md` raporu | "Model gereksinimleri okuyup senaryo yazdı, Python bunları API'de denedi. 17 senaryodan 14'ü uyumlu. 3 farkta model yanılmış, uygulama doğru. Bu yüzden farklar hattı durdurmuyor." |
| 7-8 | Kırmızı build: AI Agent Test kaldı, Deploy atlandı; hemen `git revert` ve push (bölüm 3A) | "Kural 1 silinen testi adıyla yazdı, Deploy atlandı. Geçmişi silmiyorum, revert ile geri alıyorum." |
| 8-9 | `ai-agent-ozet.md` ve canlı site (25173) | "Bu rapor hangi aşamanın neden kaldığını özetliyor. Canlı site bu sırada eski sağlam sürümle çalışıyor." |
| 9-10 | #41: Deploy aşamasının konsol çıktısı | "Burada bütün testler geçti ama sürüm canlıda çalışmadı. Dağıtım sonrası kontrol bunu yakaladı ve önceki sürüme döndü." |
| 10-11 | Geri alma build'i; yetişmediyse eski örneği #40 | "Silinen test geri geldi, hat yeniden yeşil." |

E2E aşaması build başladıktan yaklaşık 40 saniye sonra başlar ve 17 saniye sürer. O sırada 17900 sekmesi açık olsun.

**İsteğe bağlı: E2E'yi Mac'teki gerçek Chrome'da göstermek** (proje klasöründe, yaklaşık 2 dakika):

```bash
(set -a; . ./.env; set +a; E2E_BROWSER=local E2E_SLOW_MS=800 mvn -B -f backend/pom.xml -Pe2e test-compile failsafe:integration-test failsafe:verify)
```

- Jenkins build'i çalışmıyorken başlat: ikisi aynı test ortamını kullanır, Run aşaması onu silip yeniden kurar.
- Test bitene kadar klavyeye ve fareye dokunma. Chrome öne gelir, yazdıkların forma karışır ve test kalır (01.01.2027'de oldu).
- Sunumdan önce internet varken bir kez çalıştır: Chrome güncellendiyse Selenium uygun ChromeDriver'ı indirir.

Hoca iki isteği peş peşe söylerse iki ayrı commit yap, tek push'ta gönder: ajan ikisini aynı raporda Kural 1 ve Kural 2 olarak gösterir. Geri alma: `git revert --no-edit HEAD~2..HEAD`, sonra `git push`. (Birlikte yalnızca geçici klonda, yerel komutla denendi; Jenkins'te ayrı ayrı denendi.)

## 3. Hocanın iki isteği

Beklemeden sonuç görmek için yerel komut. Yalnızca kuralları çalıştırır, birkaç saniye sürer:

```bash
python3 ai-agent/agent.py --base origin/main --no-ai
```

- Commit'ten sonra, push'tan **önce** çalıştırılır. Push'tan sonra `origin/main` de ilerler, fark görünmez.
- Bilgisayarda kapsam raporu olmalıdır. Rapor yoksa README'deki `mvn -B clean verify` komutu onu üretir.

### A. "Şu testi sil"

1. Hocanın seçtiği testi `@Test` satırıyla birlikte sil (ya da dosyayı sil).
2. Gönder:

```bash
git commit -am "Sunum: <test adı> testini sil"
git push
```

3. Beklenen: AI Agent Test kırmızı, Deploy atlanır. Raporda:
   `[KALDI] Kural 1: Test artık çalışmıyor (silinmiş): LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords`
4. Geri al:

```bash
git revert --no-edit HEAD
git push
```

Daha önce denendi: #27 kırmızı, #28 yeşil. Testi yoruma almak veya `@Disabled` yazmak da aynı kurala takılır.

### B. "Yeni metot ekle"

1. Metodu `service` paketindeki bir sınıfa `public` olarak yaz. Hazır örnek, `DepartmentService.java`:

```java
    public boolean isActive(Integer departmentId) {
        return load(departmentId).isActive();
    }
```

2. Gönder:

```bash
git commit -am "Sunum: testsiz isActive metodunu ekle"
git push
```

3. Beklenen: 44 test geçer, AI Agent Test kırmızı olur. Raporda:
   `[KALDI] Kural 2: Yeni service metodu hiç test edilmemiş: DepartmentService.isActive`
   (Yerel komut "Yeni metot raporda yok" yazar; aynı kuraldır, rapor eski koddan üretildiği için cümle farklıdır.)
4. Geri al:

```bash
git revert --no-edit HEAD
git push
```

Daha önce denendi: #29 kırmızı, #30 yeşil.

**Hoca "o zaman testini yaz" derse** geri alma; `DepartmentStatusTest.java` içine ekle ve push et:

```java
    @Test
    void k4_shouldTellThatDepartmentIsActive() {
        givenDepartment(true);

        assertEquals(true, service.isActive(DEPARTMENT_ID));
    }
```

30.12'de geçici bir klonda denendi: dört kural da geçti.

**Dikkat**

- Metot `controller` veya `repository` paketine yazılırsa Kural 2 görmez. Bu ajanın bilinen sınırıdır; hoca isterse açıkça söyle.
- Var olan bir metotla aynı adı taşıyan metot ve `public` olmayan metot yeni sayılmaz: hat yeşil kalır (denendi). Yeni bir ad seç, `public` yaz.
- Testin içinden yalnızca assert silinirse ajan uyarı yazar, hattı durdurmaz. `@ValueSource` listesinden sınır değerleri silinince uyarı da çıkmadı (denendi).
- `git revert HEAD` yalnızca son commit'i geri alır. Arada başka commit varsa `git log --oneline -5` ile doğru numarayı bul.
- Kırmızı build'den sonra geri alınmazsa sonraki build'ler de kırmızı kalır. Ajan hep son **yeşil** build ile karşılaştırır.

## 4. Bir şey ters giderse

| Sorun | Ne yaparım? |
|---|---|
| Build uzadı veya süre yetmiyor | Test silme için #27 veya #39'u, yeni metot için #29'u açarım |
| Push'tan 30 saniye sonra build başlamadı | `ngrok/tunel.sh durum` ile bakarım; beklemeden **Build Now** derim. Webhook örneği: #48 |
| İnternet veya GitHub yok | Push yerine commit yapıp yerel ajan komutunu çalıştırırım; hattı eski build'lerden gösteririm |
| Ollama çalışmıyor | Build yine devam eder: 6a'nın kuralları karar verir, 6b senaryo çalıştırmadığını yazar. Model çıktısını son yeşil build'den gösteririm |
| Docker çalışmıyor | Eski build'leri gösteririm. #15 tam bu durumun kaydıdır |
| E2E beklenmedik biçimde kaldı | Build'e eklenen ekran görüntüsünü açarım. Örnek: #24 |
| Gerçek Chrome modu açılmadı veya kaldı | Komuttan `E2E_BROWSER=local` kısmını siler, 17900 sekmesinden izletirim |
| Jenkins açılmıyor | Raporların depodaki kopyalarını gösteririm (son sütun) |

| Göstermek istediğim | Build | Depodaki kopyası |
|---|---|---|
| Sekiz aşama yeşil, 44 test | #60 veya son yeşil build (#44'te 43 test) | – |
| Kalan entegrasyon testi hattı durdurdu | `ydg-deneme-a` #1 | `docs/ajan-raporlari/deneme-a-ozet.md` |
| Testlerin görmediği hatayı 6b yakaladı | `ydg-deneme-b` #1 | `docs/ajan-raporlari/deneme-b-ozet.md` |
| Silinen test yakalandı, Deploy atlandı | #39 (ilk deneme #27, o zaman Deploy yoktu) | `docs/ajan-raporlari/deploy/build-39-ozet.md` |
| Testsiz yeni metot yakalandı | #29 | `docs/ajan-raporlari/build-29-rapor.md` |
| Bozuk sürüm canlıdan geri alındı | #41 | `docs/ajan-raporlari/deploy/build-41-ozet.md` |
| Kalan birim testi hattı durdurdu | `ydg-hata-denemesi` #1 | `docs/ajan-raporlari/6c/hata-denemesi-1.md` |
| Webhook ile başlayan build | #48 | – |
| 6b senaryoları | #32 | `docs/ajan-raporlari/build-32-senaryolar.md` |

Son yeşil build'in kopyası yok; sunumdan önce aşamalarının ekran görüntüsünü al.

`ydg-deneme-a` ve `ydg-deneme-b` ayrı dallardır (`deneme-a-entegrasyon`, `deneme-b-ajan`), yalnızca kayıtları gösterilir. Ana işle aynı portları kullandıkları için bu iki iş ve `ydg-hata-denemesi` Jenkins'te devre dışıdır; kayıtları görünür. Bu iki dalda canlıya dağıtım da kapalıdır.

## 5. Olası sorular

**1. Neden üç ayrı test seviyesi var?**
Birim testi tek kuralı hızlıca sınar ama veritabanını görmez. Entegrasyon testi API ile veritabanının birlikte çalıştığını, E2E testi kullanıcının işini ekrandan bitirebildiğini gösterir. Seviyeleri dosya adı ayırıyor: `backend/pom.xml`.

**2. Parola testindeki değerleri nasıl seçtin?**
Sınır değer analiziyle. Kural en az 8 karakter ve en fazla 72 bayt olduğu için 7, 8, 9 karakteri ve 71, 72, 73 baytı denedim; hatalar en çok sınırda çıkar. `PasswordPolicyTest.java`

**3. Garanti testinde hangi tekniği kullandın?**
Karar tablosu. Başlangıç ve bitiş tarihinin boş, dolu ve sıralı olma durumlarını tabloya yazdım, her satır için test yazdım. `AssetWarrantyTest.java`

**4. Giriş kilidini 15 dakika beklemeden nasıl sınadın?**
Saati testte ben veriyorum (`Clock.fixed`). Kilidin bitmesine 1 saniye kala girişin reddedildiğini, 15 dakika dolunca kabul edildiğini kontrol ettim. `LoginLockTest.java`

**5. Stub nedir, nerede kullandın?**
Gerçek nesnenin yerine geçen ve benim belirlediğim cevabı dönen sahte nesnedir. Departman testinde veritabanı yerine "aktif çalışan var" cevabını stub veriyor, ben yalnızca kuralı sınıyorum. `DepartmentStatusTest.java`

**6. Entegrasyon testi gerçekten veritabanına bağlanıyor mu?**
Evet, Docker'daki PostgreSQL'e bağlanıyor. Jenkins konsolunda `Database version: 16.13` yazıyor; bilgisayarımdaki PostgreSQL ise 14. `Jenkinsfile`, `application-test.properties`

**7. Aynı cihaz iki kişiye zimmetlenirse ne olur?**
İkinci istek 409 alır. Kuralı veritabanı da koruyor: bir cihazın yalnızca bir aktif zimmeti olabilir. `AssignmentApiTest.java` (K2), `database/02_indexes.sql`

**8. Çalışan başkasının cihazını görebilir mi?**
Hayır, 403 alır ve cevapta cihaz bilgisi olmaz. Kontrol ekranda değil, backend'de yapılıyor. `AccessApiTest.java`, `AssetService.java`

**9. Testler birbirinin verisini bozmuyor mu?**
Entegrasyon testlerinde `@Transactional` var, test bitince yazılanlar geri alınıyor. Zimmet ve talep E2E testlerinde her çalıştırmada benzersiz bir etiket veya başlık kullanıyorum. `TicketApiTest.java`, `AssignmentE2ETest.java`

**10. Selenium'da sayfanın yüklenmesini nasıl bekliyorsun?**
`WebDriverWait` ile öğe hazır olunca devam ediyorum, en fazla 10 saniye. Bir yerde bunu unutmuştum, #24 bu yüzden kaldı; yardımcı metoda bekleme ekleyerek düzelttim. `E2ETestBase.java`

**11. Bir test kalırsa hat gerçekten duruyor mu?**
Evet. Parola kuralını ayrı bir dalda bilerek bozdum: 24 testten 2'si kaldı, sonraki aşamalar atlandı. Aynısını entegrasyon testinde de denedim: öncelik kontrolünü kaldırınca K2 kaldı ve hat durdu. `Jenkinsfile`, `docs/ajan-raporlari/deneme-a-ozet.md`

**12. Test silinince testler geçiyor, ajan bunu nasıl anlıyor?**
Son yeşil build'den bu yana olan git farkına bakıyor. Önce var olan bir test artık yoksa, yoruma alınmışsa veya `@Disabled` olmuşsa aşama kalıyor. `ai-agent/agent.py`

**13. Kararı yapay zekâ mı veriyor?**
Hayır, 6a'da kararı Python'daki dört kural veriyor. Model yanılabilir; bu yüzden onun yazdıkları raporda "doğrulanmadı" başlığında duruyor. `ai-agent/agent.py`, `ai-agent/advisor.py`

**14. Neden `qwen3:4b-instruct`?**
İki modeli aynı görevle karşılaştırdım ve ölçütü önceden yazdım. Qwen 4, Gemma 12 uydurma yaptı; ikisi de zayıf ama Qwen daha az yanıltıyor. `docs/model-karsilastirma/SONUC.md`

**15. 6b'deki 3 uyuşmazlık uygulama hatası mı?**
Hayır, üçünü de inceledim; model yanlış sonuç beklemiş. Örneğin çalışan öncelik belirleyemez, ama model bunun kabul edileceğini sanmış. `docs/ajan-raporlari/build-32-senaryolar.md`

**16. Ajanın senaryoları gerçek bir hatayı buldu mu?**
Kendiliğinden var olan bir hata bulmadı; bilerek eklediğim hataları buldu. Jenkins'te konum eklemeyi ayrı bir dalda bozdum: 43 test geçti, ama ajan 500 hatasını yakaladı ve Deploy atlandı. Geçici kopyada eklediğim beş hatadan da dördünü yakaladı. `ai-agent/scenarios.py`, `docs/ajan-raporlari/deneme-b-ozet.md`

**17. Bütün kod test ediliyor mu?**
Hayır. Zimmet, yetki ve giriş gibi kritik on metoda öncelik verdim. Ajan kritik olmayan 113 service metodunun birim ve entegrasyon testlerinde çalışmadığını uyarı olarak yazıyor. `ai-agent/critical_methods.json`, `ai-agent-rapor.md`

**18. Test ettiğin sürümle canlıya kurduğun sürüm aynı mı?**
Evet, yeniden derlemiyorum; testlerin çalıştığı Docker imajını etiketleyip kuruyorum. Betik imaj kimliklerini karşılaştırıyor. `docker/canli/deploy.sh`

**19. Canlıda sorun çıkarsa ne oluyor?**
Dağıtımdan sonra imaj, sağlık adresi ve web sayfası kontrol ediliyor. Biri kalırsa önceki sürüm geri kuruluyor ve build kırmızı oluyor; bunu #41'de denedim. Veritabanı geri alınmıyor. `docs/DEPLOY_KARARLARI.md`

**20. Parolalar nerede? Yapay zekâyı nerede kullandın?**
Parolalar Jenkins Credentials'ta ve git'e girmeyen `.env` dosyasında. Yapay zekâyı kod ve test yazarken kullandım; önemli prompt'ları ve sonuçlarını kaydettim. `Jenkinsfile`, `docs/PROMPT_GUNLUGU.md`

**21. Runner nedir, neden GitHub Actions değil Jenkins?**
Runner, GitHub Actions'ta işi çalıştıran makinedir; Jenkins'teki karşılığı agent'tır. Dersin hedef akışında Jenkins vardı. Ayrıca Jenkins benim Mac'imde çalıştığı için yerel Docker'a, Ollama'ya ve canlı ortama doğrudan erişiyor. GitHub'ın kendi runner'ı bunlara erişemezdi; Actions ile de yapılabilirdi ama Mac'ime kendi runner'ımı kurmam gerekirdi. `Jenkinsfile` (`agent any`)

**22. Selenium gerçek tarayıcıda mı çalışıyor?**
Evet, iki modda da gerçek tarayıcıda; headless kullanmıyorum. Jenkins'te Docker'daki Chromium sanal ekranda açılıyor ve 17900'den izleniyor. `E2E_BROWSER=local` ile aynı testler Mac'imdeki Google Chrome'da, boş bir geçici profille çalışıyor. `E2ETestBase.java`
