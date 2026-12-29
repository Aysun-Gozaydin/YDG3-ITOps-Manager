# AI Test Ajanı: Kararlar ve Gerekçeleri

Bu belge, AI test ajanı (Adım 6) için verilen her kararın nedenini, elenen seçenekleri ve kararın sınırını tutar.
Hocanın "neden bunu seçtiniz?" sorusunun cevabı buradadır. Kararlar Aysun'a aittir (26.12.2026); değişirse bu tablo güncellenir.

## Kararlar

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Dil | Python, yalnızca standart kütüphane (`urllib.request`, `xml.etree.ElementTree`, `subprocess`) | Ajan uygulamadan ayrı bir araç; kısa ve kolay okunur. Kurulum gerektirmez, Jenkins'te doğrudan `python3` ile çalışır. | Java (uygulamayla aynı dil ama ajan için fazla tören); Python + pip paketleri (LangChain, requests: kurulum ve sürüm yükü) | Ollama'ya HTTP isteği ve JSON elle kurulur; hazır ajan kütüphanelerinin kolaylıkları yok. |
| Model | **`qwen3:4b-instruct`, 1. turun promptuyla (rol açıklaması yok)** (Aysun, 26.12). Ajanda cevap en fazla 2048 token; bozuk JSON gelirse modelin bölümü atlanır. Ayrıntı: `docs/model-karsilastirma/SONUC.md` ve `tur2/SONUC.md` | 1. tur (aynı prompt, sıcaklık 0, seed 42, JSON şeması, 3 metot × 3): önceden yazılan ölçütle qwen kazandı (uydurma 4, gemma 12; ikisi de sığdı, JSON 18/18). 2. tur (iki modele aynı rol açıklaması): qwen bir bozuk JSON ile elendi, kazanan gemma (uydurma 8, qwen 3). Ajan rol açıklamasız promptu kullanacağı için o koşulun sonucu, qwen, seçildi. Yerel model: kod dışarı çıkmaz. | `gemma3:4b` (daha çok kural buluyor, 12/22, ama uydurması qwen'in 2–3 katı ve kendi içinde çelişiyor); rol açıklamalı prompt (`create`'te az iyileştirdi, qwen'i döngüye soktu, 16 sn yavaşlattı); bulut ve 7B+ modeller | **İki model de zayıf:** qwen 22 kuralın 9'unu buldu; soğuk ilk cevap sonrakilerden farklı; `isEmployee()` gibi rol adlarını yanlış okuyabiliyor. Model çıktısı rapora doğrulanmamış öneri olarak girer, pipeline kararını vermez. |
| Kararı kim verir | Pipeline'ı **kurallar** durdurur; AI riski açıklar ve test önerir | Aynı kod için sonuç hep aynı olmalı. Model aynı girdiye farklı cevap verebilir; kırmızı/yeşil kararı ona bırakılırsa sunumda tekrarlanamaz. | Modelin "bu değişiklik riskli mi?" cevabıyla aşamayı durdurmak | AI'ın yorumu raporda bilgi olarak kalır; kuralların görmediği bir riski AI fark etse bile aşama kalmaz. |
| Modelin görevi (`ai-agent/advisor.py`) | Yalnızca kuralların bulduğu sorunlar ve azalan assert uyarıları için riski açıklar ve test senaryosu önerir. Sorun yoksa model yüklenmez. Prompt 1. turunkiyle karakteri karakterine aynı (`SYSTEM`, `SCHEMA` `compare_models.py`'den); gereksinim satırı `critical_methods.json`'daki `requirement` alanından (kaynak: CLAUDE.md, `AUTHENTICATION_AND_USER.md`, `ASSET.md`). Silinen, kapatılan veya assert'i azalan test için, `tests` alanında o sınıfı listeleyen kritik metotların gereksinimleri girer (eşleme test dosyaları okunarak yazıldı) | Modelin ölçülen işi bu (karşılaştırma); kritik olmayan 114 testsiz metot için yorum hem uzun sürer hem raporu boğar | Her testsiz metot için yorum | Eşleme elle tutulur: yeni bir test sınıfı `tests`'e eklenmezse onun için "kayıtlı gereksinim yok" yazar. Yalnızca hazırlık için çağıran sınıf sayılmaz (ör. `AccessApiTest.k3` zimmet ucunu çağırır ama Spring Security reddeder, `assign` çalışmaz; bağlanmadı). `TicketService.create`'e 27.12'de `TicketCreateApiTest` bağlandı. Yeni metotta gereksinim kayıtlı değildir. Model gereksinim cümlelerini "koddan çıkardığı kurallar" listesine kopyalayabiliyor (kanıt D). |
| Model çağrısının sınırları | En fazla 3 çağrı (`--ai-max-calls`), her biri 180 sn zaman aşımı (`--ai-timeout`), cevap en fazla 2048 token, `num_ctx` 4096. Kullanıcı mesajı en fazla 5244 karakter: (4096 − 2048 − 300) token × 3 karakter. İş bitince `keep_alive 0` ile bellekten çıkarılır ve `/api/ps` ile doğrulanır | Aşama en kötü ~9 dk sürer. 1. turda karakter/token 3,56–3,65 ölçüldü; 3 güvenli taraf. 2. turda sınırsız bir çağrı 10,5 dk bitmemişti | Sınırsız çağrı; sabit 6000 karakterlik diff | Sınırı aşan kod kesilir; kesildiği hem prompta hem rapora yazılır. Ollama prompt token'ı 2048'i aştığını bildirirse rapora not düşülür. Sorun 3'ten fazlaysa kalanlar "çağrı sınırı" ile yorumsuz kalır. |
| Modelin hataları | Ollama kapalı, zaman aşımı, sınıra dayanan cevap, bozuk JSON, beklenmeyen hata: hepsi yakalanır, raporda "AI yorumu alınamadı: <neden>". Bağlantı hatası ve zaman aşımında kalan çağrılar yapılmaz; bozuk JSON'da yalnızca o madde yorumsuz kalır. **Çıkış kodu model çağrılmadan önce kuralların sonucuyla kesinleşir** | Model pipeline kararını vermediği için onun arızası da aşamayı düşürmemeli; tersi, Ollama kapalıyken her build'i kırmızı yapardı | Model hatasında çıkış kodu 2 | Model hiç çalışmasa da aşama kurallara göre geçer veya kalır; bunu rapordan ("AI yorumu alınamadı") görmek gerekir. |
| Rapor | Markdown: `backend/target/ai-agent-rapor.md` (`--out`). Önce sonuç ve çıkış kodu, sonra "Kural sonuçları" tablosu ve uyarılar, sonra "AI önerisi, doğrulanmadı" (her madde: risk, modelin kuralları, senaryo tablosu). Konsol çıktısı eskisi gibi; `--no-ai` yalnızca kurallar | Hocanın ve geliştiricinin okuyacağı belge; modelin sözünün kural sonucu gibi görünmemesi | Yalnızca konsol; JSON rapor | Modelin cevabı doğrulanmaz: kanıttaki raporda bile yanlış senaryolar var (aşağıda). |
| Kapsam | Kritik metotlar (aşağıdaki liste) ve yeni eklenen service metotları. Diğer testsiz metotlar raporda yalnızca **uyarı** | Test öncelikleriyle aynı: önce zimmet, iade, devir ve yetki. Her testsiz metodu hata saymak eski, düşük riskli kod yüzünden aşamayı hep kırmızı yapardı. | Tüm metotlarda kapsam eşiği (ör. %80) | Kritik listede olmayan eski bir metodun testi azalırsa yalnızca uyarı çıkar. |
| Ölçüm | JaCoCo **dal** kapsamı + git farkı | Dal kapsamı `if`/`else` kollarının ikisinin de denenip denenmediğini gösterir; satır kapsamı tek kolu denenen kodu da "kapsandı" sayar. Git farkı neyin yeni veya silinmiş olduğunu söyler. | Yalnızca satır kapsamı; PIT ile mutasyon testi (derste yok, yavaş) | E2E testleri ölçüme girmez (aşağıda). Kapsam testin **doğru** kontrol yaptığını değil, kodun **çalıştığını** gösterir. |
| Kural 1 | Git farkında **artık çalışmayan** bir test varsa aşama kalır (E2E dahil): silinmiş, yoruma alınmış veya `@Disabled` ile kapatılmış (metot ya da sınıf). Mesaj hangisi olduğunu söyler. Test dosyasındaki assert sayısı azaldıysa yalnızca uyarı verilir | Kapsam her silmeyi yakalamaz: örneğin `LoginLockTest` silinse bile `login` metodu `LoginApiTest`'te çalışmaya devam eder. Testi yoruma almak veya `@Disabled` eklemek de silmekle aynı sonucu verir: test koşmaz. Aramadan önce Java yorumları temizlenir; yoksa yorumdaki `@Test` hâlâ test sayılırdı. Assert azalması her zaman kötü değildir (iki kontrol birleştirilmiş olabilir); kararı kurala değil, sonraki parçada AI yorumuna bırakıldı. | Yalnızca gerçek silmeyi yakalamak (ilk sürüm); assert azalmasında da aşamayı durdurmak (yanlış alarm riski) | Test dosyasının yeniden adlandırılması yanlış alarm verir. Assert sayısı yalnızca `assert…(` çağrılarıyla sayılır; E2E'deki `wait.until` kontrolleri sayılmaz. |
| Kabul listesi (Kural 1) | `ai-agent/accepted_removals.json` (boş başlar): bilinçli silinen veya kapatılan test için `test`, `reason`, `by`, `date`. Kayıt yalnızca son başarılı build'den (base) sonra eklendiyse silmeyi kabul eder; konsola ve rapora `[KABUL]` yazılır. Boş alanlı kayıt: çıkış kodu 2. Aralıkta karşılığı olmayan kayıt: "artık gerekli değil, listeden çıkar" uyarısı | Base son yeşil build'de kaldığı için bilinçli bir silme hattı sürekli kırmızı tutardı. Gerekçe ayrı bir commit'le git'te görünür (`--update-baseline` ile aynı mantık) | Commit mesajında işaret (kabul edilenler tek yerde görünmez); base = önceki build (sonraki herhangi bir push silmeyi gerekçesiz yeşile çevirirdi) | Gerekçenin doğruluğunu ajan denetlemez, yalnızca boş olmadığını. Eski kayıt, aynı testin yeniden silinmesini kabul etmez; yeniden kabul için yeni tarihli kayıt gerekir. Yalnızca Kural 1 içindir; kapsam düşüşü `--update-baseline` ile kabul edilir. |
| Kural 2 | Git farkında yeni eklenen bir service metodu hiç test edilmemişse (birleşik raporda satır kapsamı 0) aşama kalır | Hocanın sunum denemesi: "yeni metot ekle". Yeni iş kuralı testsiz girmesin. | Yeni metodun kapsamı için yüzde eşiği | "Hiç çalışmamış" ölçülür; zayıf bir test bile kuralı geçirir (kalite AI raporunda yorumlanır). |
| Kural 3 | Kritik bir metodun dal kapsamı kayıtlı değerin altına düşerse aşama kalır | Bir test silinmeden içi boşaltılırsa veya kontrolü azaltılırsa Kural 1 yakalamaz; kapsam düşüşü yakalar. | Sabit bir eşik (%80): bugünkü değerlerin çoğu altında, aşama ilk günden kırmızı olurdu | Kayıtlı değer 6a'da dosyaya yazılır; kapsam bilerek artınca kayıt da güncellenmelidir. |
| Kural 4 | Kritik bir metot hiç test edilmemişse (satır kapsamı 0) veya raporda yoksa aşama kalır | Kural 3 yalnızca düşüşü yakalar; 0'ın altına düşülemez. `TicketService.create` 0/18 ile hiç fark edilmeden kalırdı. Aysun'un kararı (26.12): testi hemen yazılmaz, önce ajan yakalasın. Raporda olmayan kritik metot (adı değişmiş veya silinmiş) de sessizce geçmesin. | Kritik ama testsiz metotları yalnızca uyarıyla geçmek; kayıtlı değere sabit bir alt sınır koymak | Jenkins #25'te aşama bu kuralla kaldı (rapor: `docs/ajan-raporlari/build-25.md`); 27.12'de `TicketCreateApiTest` yazıldı, kayıtlı değer 0/18 → 14/18. Zayıf bir test bile kuralı geçirir. |
| Karşılaştırma aralığı | `--base <commit>` ile `git diff <base> HEAD`: aradaki bütün commit'lerin toplam farkı. Jenkins'te son başarılı build'in commit'i verilecek | Birlikte push edilen beş commit'ten hiçbiri atlanmasın; silme ilk commit'te, son commit yalnızca belge olsa da yakalanır (kanıt: senaryo c). | Yalnızca son commit (`HEAD~1..HEAD`): aynı push'taki önceki commit'ler denetlenmezdi | `<base>` yanlış verilirse aradaki değişiklikler denetlenmez. Kural 3 ve 4 git farkından bağımsızdır, her zaman çalışır. |
| Kayıtlı değerler | `ai-agent/critical_methods.json`; yalnızca `--update-baseline` komutuyla, elle güncellenir | Ajan değerleri kendisi düşürseydi bir düşüş bir sonraki build'de "yeni normal" olur ve kaybolurdu. | Her başarılı build'de kayıtları otomatik güncellemek | Kapsam bilerek artınca kayıt elle güncellenmezse yeni kazanım korunmaz. Güncelleme komutu düşük değeri de yazar; o karar insanındır. |
| Çıkış kodları | 0 sorun yok, 1 kural ihlali, 2 ajan çalışamadı (rapor yok, commit yok, JSON bozuk) | "Kod sorunlu" ile "ajan çalışamadı" ayrılır. Rapor yokken "sorun yok" demek, hiç ölçmeden yeşil vermek olurdu. | Hata durumunda da 1 | Jenkins'te 1 ve 2 aynı görünür (kırmızı); fark konsoldaki mesajdadır. |
| JaCoCo sürümü | 0.8.16 | Java 25'i resmî destek 0.8.14'te geldi ("JaCoCo now officially supports Java 25", jacoco.org değişiklik geçmişi); 0.8.16 bu desteği koruyan en son kararlı sürüm (Maven Central'da `release`). | 0.8.13 (Java 25 desteği yalnızca deneysel); 0.8.17 (henüz snapshot) | Java sürümü yükselirse JaCoCo da yükseltilmeli. |
| Ajanın test JVM'ine bağlanması | `argLine` içinde sabit `-javaagent` (surefire → `jacoco-unit.exec`, failsafe → `jacoco-it.exec`) | Jenkins entegrasyon testlerini `mvn failsafe:integration-test` ile doğrudan çağırır; yaşam döngüsü çalışmadığı için `prepare-agent` devreye girmez ve entegrasyon kapsamı sessizce boş kalırdı. Sabit `argLine` her çağrıda çalışır, Jenkinsfile değişmez. | `jacoco:prepare-agent` / `prepare-agent-integration`; Jenkinsfile'a `jacoco:prepare-agent` eklemek | Ajan yolu yerel Maven deposuna bağlı (`settings.localRepository`); jar bir `test` bağımlılığı olarak indirilir. |
| Birleşik rapor | `jacoco:merge` → `target/jacoco-merged.exec`; `jacoco:report` → `target/site/jacoco-merged/` (XML ajan için, HTML göz için) | Bir metot birim testinde, öteki yalnızca entegrasyonda çalışıyor; ayrı raporlarda her biri eksik görünür. | İki ayrı rapor; `report-aggregate` (çok modüllü projeler için) | `mvn verify` raporu kendisi üretir; Jenkins'te AI aşaması `mvn jacoco:merge@merge-results jacoco:report@merged-report` çağıracak. |
| E2E ve kapsam | E2E profilinde JaCoCo kapalı (`argLine` boş) | E2E'de uygulama Docker'da çalışır; test JVM'i uygulama kodunu yüklemez, ölçülecek bir şey yok. | Docker'daki API'ye de ajan takmak (imaj ve compose değişir, karmaşık) | E2E testleri yalnızca Kural 1 (silinen test) ile korunur. |

## Kritik metotlar ve şu anki dal kapsamı

Ölçüm: 26.12.2026, Jenkins'teki sırayla (`clean compile` → `test` → Docker test veritabanında `failsafe:integration-test` → `merge` + `report`). Birim 24, entegrasyon 11 test.

| Öncelik | Metot | Neden kritik | Yalnızca birim | Yalnızca entegrasyon | Birleşik (dal) |
|---|---|---|---|---|---|
| 1 | `AssignmentService.assign` | Zimmet | 0/6 | 3/6 | **3/6 (%50)** |
| 1 | `AssignmentService.returnAsset` | İade | 0/4 | 1/4 | **1/4 (%25)** |
| 1 | `AssignmentService.transfer` | Devir | 0/8 | 4/8 | **4/8 (%50)** |
| 1 | `AssetService.get` | Yetki: çalışan başkasının cihazını göremez | 0/4 | 3/4 | **3/4 (%75)** |
| 2 | `TicketService.create` | Çalışan öncelik belirleyemez | 0/18 | 14/18 | **14/18 (%78)** (27.12, `TicketCreateApiTest`; önce 0/18) |
| 2 | `TicketService.changeStatus` | Kapanış açıklaması zorunlu | 0/24 | 11/24 | **11/24 (%45)** |
| 2 | `AuthService.login` | Giriş ve geçici kilit | 12/16 | 8/16 | **12/16 (%75)** |
| 2 | `PasswordPolicy.validate` | Parola kuralı | 8/8 | 0/8 | **8/8 (%100)** |
| 3 | `AssetValidation.validateWarranty` | Garanti tarihleri | 10/10 | 0/10 | **10/10 (%100)** |
| 3 | `DepartmentService.changeStatus` | Aktif çalışanı olan departman pasife alınamaz | 5/6 | 0/6 | **5/6 (%83)** |

Notlar:
- **Entegrasyon kapsamının Jenkins yolunda ölçüldüğünün kanıtı:** `TicketService.changeStatus` birim raporunda 0/24, birleşik raporda 11/24. Bu dallar yalnızca `TicketApiTest`'ten gelebilir.
- **Birleştirmenin kanıtı:** `AuthService.login` iki raporda da kapsanıyor (`LoginLockTest` ve `LoginApiTest`). Birleşik değer ikisinden de küçük değil.
- **Açık boşluk:** `TicketService.create` hiçbir ölçülen testte çalışmıyor; `TicketApiTest` talebi hazırlıkta doğrudan veritabanına yazıyor. `TicketE2ETest` talebi arayüzden açıyor, ama E2E ölçüme girmiyor. Kural 3 bunu yakalayamazdı (0'ın altı yok); bu yüzden Kural 4 eklendi ve ajan bugün bu metot yüzünden aşamayı kırmızı yapıyor.
- **Listede olmayan örnek:** `AssignmentService.acknowledge` (teslim onayı) hiçbir testte yok. Kritik listede olmadığı için 6a raporunda yalnızca uyarı olarak görünür. Listeye alınırsa Kural 4 yüzünden aşama, testi yazılana kadar kırmızı kalır.

## Ajanın yakalayamadıkları (kural kısmı)

| Durum | Neden yakalanmaz | Kısmen yakalayan |
|---|---|---|
| Testin içindeki kontrolün zayıflatılması (assert silinmeden değiştirilmesi, ör. beklenen değerin gevşetilmesi) | Kod yine çalışır, kapsam ve assert sayısı değişmez | Yok; assert **silinirse** uyarı çıkar, AI yorumlar (sonraki parça) |
| Testin JUnit dışı yollarla kapatılması (`assumeTrue(false)`, `@EnabledIf`, `@Tag` ile hariç tutma, pom'da `exclude`) | Kural 1 yalnızca silme, yorum ve `@Disabled`'a bakar | Kritik metodun kapsamı düşerse Kural 3 |
| Test dosyasının yeniden adlandırılması | Eski ad silinmiş görünür: yakalanmaz değil, gereksiz yere kalır (yanlış alarm) | – |
| Metin bloğu (`"""`) içinde `//` veya `/*` geçmesi | Yorum temizliği metin bloklarını ayrıca tanımaz; nadiren yanlış sonuç verebilir | – |
| `service` dışındaki paketlere (controller, repository), SQL trigger'larına ve frontend'e eklenen yeni kod | Kural 2 yalnızca `service` paketindeki yeni `public` metotlara bakar | Kritik metotlardan geçiyorsa Kural 3/4 |
| Gövdesi değişen, kritik olmayan eski metot | "Yeni" sayılmaz, kayıtlı değeri yok | Raporda yalnızca uyarı (hiç çalışmıyorsa) |
| Aşırı yüklenmiş metotlar | Aynı adlı metotlar tek metot gibi toplanır | – |
| Raporun eski koddan üretilmiş olması | Ajan yalnızca metotların raporda olup olmadığına bakar | Yeni metot veya kritik metot raporda yoksa Kural 2/4 |
| Yanlış `--base` | Aradaki değişiklikler hiç denetlenmez | Kural 3 ve 4 (git farkına bağlı değil) |
| E2E testinin içinin boşaltılması | E2E kapsam üretmez; metot durduğu sürece Kural 1 görmez; `wait.until` kontrolleri assert sayılmaz | – |

## Kanıt (26.12.2026, geçici klonda; ana proje değişmedi)

Kural 1 güçlendirildikten sonra dokuz senaryo yeni ajanla yeniden çalıştırıldı; a-f'nin bulguları ve çıkış kodları değişmedi. Raporu yeniden üretilenler: a, b, d. Ötekilerde (git farkına bağlı kurallar) a'nın raporu kullanıldı. Ayrıca ana projede son 10 gerçek commit'e karşı (`--base HEAD~10`) yanlış alarm çıkmadı.

| Senaryo | Değişiklik | Sonuç | Çıkış kodu |
|---|---|---|---|
| a | Değişiklik yok | Yalnızca Kural 4: `TicketService.create` | 1 |
| b | `LoginLockTest.java` silindi | Kural 1 (dosya, 5 test) + Kural 3 (`AuthService.login` 12/16 → 8/16) + Kural 4 | 1 |
| c | İki commit: 1) `LoginE2ETest.java` silindi, 2) yalnızca belge | Kural 1 (dosya, 2 test) + Kural 4; silme ilk commit'te olduğu hâlde yakalandı | 1 |
| d | `AssignmentService`'e testsiz `public int countActive()` | Kural 2 (`AssignmentService.countActive`) + Kural 4 | 1 |
| e | Yalnızca `README.md` | Yeni sorun yok; yalnızca (a)'daki Kural 4 | 1 |
| f | Rapor yolu yanlış / commit yok | "JaCoCo raporu bulunamadı" / "Karşılaştırılacak commit bulunamadı" | 2 |
| g | `TicketApiTest.k1` `/* … */` ile yoruma alındı | Kural 1 (yoruma alınmış) + Kural 4; uyarı: `TicketApiTest` assert 9 → 5 | 1 |
| h | `@Disabled`: `AssignmentApiTest.k2` metodu ve `DepartmentStatusTest` sınıfı | Kural 1: 4 test (@Disabled ile kapatılmış: 1 metot + sınıftaki 3 test) + Kural 4 | 1 |
| i | `AccessApiTest`'ten bir `assertEquals` silindi | Yeni sorun yok; uyarı: `AccessApiTest` assert 14 → 13; yalnızca Kural 4 | 1 |



## Kanıt: model bölümü (27.12.2026, geçici klonda; Ollama servisi kapatılmadı)

İki durum, her biri beş biçimde. A: `AssignmentApiTest`'ten bir `assertEquals` silindi; `TicketService.create` çıkarılmış bir yapılandırma kopyası kullanıldı (yalnızca uyarı, beklenen 0). B: `LoginLockTest.g2` silindi (Kural 1 + bugünkü Kural 4, beklenen 1). Her çalıştırmadan önce ve sonra `ollama ps` boştu.

| Durum | Modelsiz (`--no-ai`) | Normal | Ollama kapalı (`--ollama-url http://127.0.0.1:9`) | Zaman aşımı (`--ai-timeout 1`) | Bozuk JSON (`--ai-max-tokens 20`) |
|---|---|---|---|---|---|
| A | 0 | 0; 1/1 madde yorumlandı (95 sn) | 0; "bağlanılamadı … Connection refused" | 0; "zaman aşımı (1 sn)", model çıkarıldı | 0; "20 token sınırında kesildi; JSON yarım kaldı" |
| B | 1 | 1; 3/3 madde yorumlandı (108 sn) | 1; 0/3, bağlanılamadı | 1; 0/3, zaman aşımı, kalan çağrılar yapılmadı | 1; 0/3, üçü de kesildi |

C (gerçek kapsamla): `PasswordPolicyTest.shouldRejectPasswordMadeOfSpaces` silindi, birim testleri klonda yeniden çalıştırılıp birleşik rapor üretildi. Kural 1 + Kural 3 (`PasswordPolicy.validate` 8/8 → 7/8) + Kural 4, çıkış kodu 1. Yeni gereksinim Kural 3 maddesinin promptuna girdi; silinen testin maddesine girmedi. 4 maddeden 3'ü yorumlandı, dördüncüsü (assert uyarısı) "çağrı sınırı (3)" ile yorumsuz kaldı. Modelin önerilerinde hatalar var: 9 karakterlik `"password1"`i 8'den kısa saydı; `TicketService.create` için "çalışanın BT personeli olup olmadığı kontrol edilmemiştir" dedi (kontrol `isEmployee()` ile var). Rapor başlığının "doğrulanmadı" demesinin nedeni bu.

D (kapsamı düşürmeyen test, 27.12): `LoginLockTest.g1` silindi, birim testleri klonda yeniden çalıştırıldı; `AuthService.login` dal 12/16'da kaldı, Kural 3 geçti. Kural 1 + Kural 4, çıkış kodu 1. `AuthService.login` gereksinimi hem silinen testin hem assert uyarısının promptuna girdi. 3/3 madde yorumlandı (135 sn); model assert uyarısında silinen davranışı (4 hatalı denemede kilitlenmeme) doğru buldu, ama iki maddede de gereksinim cümlelerini "koddan çıkardığı kurallar" diye tekrarladı. `--update-baseline` `tests` ve `requirement` alanlarını korudu; A ve B'nin modelsiz çıkış kodları (0, 1) değişmedi.


## Kanıt: kabul listesi (27.12.2026, geçici klonda)

Base'de boş liste. Kararı yalnızca Kural 1 versin diye `TicketService.create` çıkarılmış yapılandırma kopyası kullanıldı.

| Durum | Değişiklik | Sonuç | Çıkış kodu |
|---|---|---|---|
| 1 | `LoginLockTest.g2` silindi, kayıt yok | Kural 1 kaldı | 1 |
| 2 | Aynı silme + gerekçeli kayıt | `[KABUL]` satırı (neden, Aysun, tarih); Kural 1 geçti; raporda KABUL | 0 |
| 3 | Aynı silme + `reason` boş kayıt | "Kabul listesinde geçersiz kayıt (#1 …): boş alan: reason" | 2 |
| 4 | Base = 2'nin commit'i, yalnızca belge değişti | Uyarı: "Kabul kaydı artık gerekli değil, listeden çıkar" | 0 |
| 5 | Kayıt listede kaldı; g2 geri eklendi (yeşil), sonra yeniden silindi | Kural 1 kaldı: "kabul kaydı eski … bu silmeyi kapsamaz" | 1 |

## 6b: gereksinimden senaryo üretme ve çalıştırma (28.12.2026)

Dosya: `ai-agent/scenarios.py`. Kararlar Aysun'a aittir. Jenkinsfile'da "AI Agent Test" aşamasının ikinci adımıdır (28.12).

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Kapsam | 3 gereksinim (zimmet, talep, yetki), 6 işlem: `cihaz_zimmetle`, `cihaz_iade_al`, `talep_ac`, `talep_kapat`, `cihaz_goruntule`, `konum_degistir` | 1. ve 2. test öncelikleri; küçük ve anlatılabilir | Bütün modüller | Devir, bakım, rapor gibi işlemler denenmez. |
| Modelin girdisi | Yalnızca gereksinim cümleleri ile sabit işlem, rol ve durum listesi; kaynak kod verilmez. İşlem açıklamaları kimin yapabileceğini söylemez. Her cümlenin belgesi, bölümü ve alıntısı raporda yazar | Beklenen sonuç koddan değil gereksinimden gelmeli; koddaki hata beklentiye taşınmamalı | Kodu da vermek | Model gereksinimi yanlış okuyabilir (kanıttaki 3 yanlış alarm). |
| Modelin çıktısı | Listeden seçilmiş JSON senaryo; serbest kod ve adres yok. Python yeniden denetler; geçersiz senaryo çalışmaz, nedeni raporda yazar | Modelin yazdığı kodu çalıştırmak güvensiz ve tekrarlanamaz | Modelin test kodu veya URL yazması | Listede olmayan bir durum hiç denenmez. |
| Çağrı sayısı | İşlem başına bir çağrı, en fazla 3 senaryo (toplam 6 çağrı, 18 senaryo; ölçülen süre yaklaşık 1,5 dk) | Gereksinim başına çağrıda (ilk sürüm) `talep_kapat` hiç seçilmedi | Gereksinim başına 4 senaryo | Rol seçimi modele kalır: BT hiç denenmedi. |
| Beklenen sonuç | `KABUL` / `RED` | Gereksinim izni söyler, HTTP kodunu söylemez | Kesin HTTP kodu | Yanlış nedenle gelen ret uyumlu sayılır (ilk sürümde c hatası böyle gizlendi). |
| Gerçek sonuç | 2xx = KABUL; yalnızca 400, 403, 409 = RED. 401, 404 ve diğerleri "beklenmeyen cevap, insan kontrol etmeli" | 401 ve 404 bir iş kuralının reddi değildir | Bütün 4xx'i RED saymak | – |
| Veri kontrolü | Retten sonra veri değişmemeli, kabulden sonra değişmeli; değilse "beklenmeyen davranış" | Test kuralı: reddedilen işlem veriyi değiştirmez | Yalnızca durum koduna bakmak | Yalnızca cihaz durumu, zimmet, konum ve talep durumu karşılaştırılır. |
| Hattı ne durdurur | API 5xx: çıkış 1. API'ye ulaşılamaması veya hazırlık isteğinin başarısız olması: çıkış 2. Uyuşmazlık: 0, "insan kontrol etmeli" | Geçerli bir isteğin cevabı 5xx olamaz; bu karar modelin beklentisine bağlı değildir. Uyuşmazlıkta ise model yanılıyor olabilir | Uyuşmazlıkta durdurmak; 5xx'i yalnızca raporlamak | Gerçek bir kural hatası hattı durdurmaz; raporu insan okumalı. Hazırlık sırasındaki 5xx çıkış 2 verir. |
| Model yoksa | Çıkış 0; raporun başında "6b hiçbir senaryo çalıştırmadı" | 6a ile aynı ilke: model arızası uygulama hatası değildir | Hattı durdurmak; kayıtlı senaryoları kullanmak | Yeşil build, 6b'nin çalıştığını tek başına göstermez. |
| Hedef adres | Kodda sabit `http://localhost:18080`; parametre yok, yönlendirme ve vekil sunucu izlenmez. Parola `E2E_PASSWORD`'dan | İstekler yalnızca Docker'daki uygulamaya gitsin | Adresi parametre yapmak | Her çalıştırma `AI-...` adlı cihaz ve talepler bırakır; Jenkins'in `down -v` adımı siler. |
| Denenmeyen durumlar | Python geçerli rol × işlem × durum birleşimlerinden denenmeyenleri listeler; hiç denenmeyen rol en başta. Çıkış kodunu değiştirmez | Modelin neyi atladığı görünsün; "uyumlu" sonucu her şeyin denendiği sanılmasın | Eksikleri Python'un kendisinin denemesi | Listeler, denemez. |
| Jenkins'teki yeri | "AI Agent Test" aşamasında 6a'dan sonraki adım; 6a kalırsa 6b çalışmaz. `E2E_PASSWORD` yalnızca bu adımda, `withCredentials` ile. Aşama sınırı 25 dk. İki rapor da build'e eklenir | Kural ihlalinde hat hızlı dursun; parola gereken yerden başka yerde görünmesin | Ayrı aşama; 6a kalsa da 6b'yi çalıştırmak | 6a kaldığında 6b raporu yoktur. 9 çağrının hepsi 180 sn'ye yakın sürerse 27 dk eder, aşama zaman aşımıyla kalır; ölçülen 6b süresi 100 sn. |

### Kanıt (28.12.2026, geçici klonda; ana kod değişmedi)

Hatalar klonda tek tek açıldı ve 18080'de çalıştırıldı (YDG işleri boşken). Senaryolar sağlam uygulamada bir kez üretildi, her hatada aynen kullanıldı; böylece fark modelden değil uygulamadan gelir. f hatası, ikinci sürümün senaryoları üretilmeden önce seçildi. Sonunda ana uygulamanın imajı geri açıldı (`healthy`).

| Hata | İlk sürüm (gereksinim başına çağrı, 12 senaryo) | İkinci sürüm (işlem başına çağrı, 17 senaryo) |
|---|---|---|
| a) `AssetService.get`: sahiplik kontrolü yok | Yakalandı | Yakalandı (çalışan başkasının cihazını gördü, 200) |
| b) `TicketService.create`: öncelik kontrolü yok | Yakalanmadı (senaryo yok) | **Yakalanmadı** (beklenti ters) |
| c) Çalışana zimmetleme yetkisi açık | Yakalanmadı (cihaz zaten zimmetliydi, yine reddedildi) | Yakalandı (201) |
| d) `AssetService.addLocation` 500 veriyor | Yakalanmadı (konumu yalnızca çalışan denedi, 403) | Yakalandı (çıkış 1) |
| f) Açıklamasız talep kapatılabiliyor | Denenmedi (sonradan eklendi) | Yakalandı (200) |
| **Toplam** | **1/4** | **4/5** |

**Sağlam uygulamada yanlış alarm:** ilk sürümde 0, ikinci sürümde 3. Üçü elle incelendi; üçünde de uygulama doğru, modelin beklentisi yanlış:

| Senaryo | Model | Uygulama | Gereksinim |
|---|---|---|---|
| Çalışan, öncelikli talep, kendi cihazı | KABUL | 403 | Çalışan öncelik belirleyemez (`VERITABANI_TASARIMI.md` bölüm 4) |
| Çalışan, öncelikli talep, boştaki cihaz | KABUL | 403 | Aynı kural; ayrıca cihaz ona zimmetli değil (`CLAUDE.md` 7c) |
| Çalışan, açıklamalı talep kapatma | KABUL | 403 | Talebi Admin ve BT personeli kapatır (`CLAUDE.md` bölüm 2) |

Bir senaryo geçersiz sayıldı: aynı işlem ikinci kez yazılmıştı.

**b neden yakalanmadı:** Model "çalışan öncelik gönderirse KABUL" bekledi. Hata varken uygulama da kabul ettiği için ilk senaryo "Uyumlu" göründü: modelin yanlışı ile uygulamanın hatası birbirini örttü. Bu kuralı `TicketCreateApiTest` K2 korur (öncelik kontrolü kaldırılınca K2 kaldı, 27.12). 6b, JUnit testlerinin yerine geçmez.

**BT rolü hiç denenmedi:** 63 geçerli birleşimin 17'si denendi. Örneğin "BT personeli konum değiştiremez" kuralı 6b'de sınanmadı; raporun "Denenmeyen durumlar" bölümü bunu gösterir.

**Neden burada durduk:** Prompt'u b yakalanana kadar değiştirmek, sonucu bilinen hataya göre ayar yapmak olurdu ve yakalama oranını olduğundan iyi gösterirdi (Aysun'un kararı).

### Kanıt: Jenkins adımları (28.12.2026, #31 bittikten sonra)

Aşamanın komutları Jenkinsfile'dan okunup temiz klonda, `.env` olmadan ve boş ortam değişkenleriyle sırayla bir kez çalıştırıldı (kapsam verisi #31'in çalışma alanından alındı). 6a 4 kuralı geçti; 6b 17 senaryoyu 100 saniyede çalıştırdı (14 uyumlu, 3 insan kontrolü, çıkış 0). `E2E_PASSWORD` yalnızca 6b adımında tanımlıydı; iki rapor da oluştu, tarayıcı yeniden açıldı. `withCredentials` ve rapor arşivleme yalnızca Jenkins'te görülebilir.

## 6c: build özeti ve log analizi (29.12.2026)

Dosya: `ai-agent/build_report.py`. Çıktı: `backend/target/ai-agent-ozet.md`, her build'e eklenir. Plan Aysun'un onayıyla uygulandı (28.12).

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Bilginin kaynağı | Jenkins'in diskteki kaydı: `log`, `junitResult.xml`, build'in kendi arşivindeki 6a/6b raporları | Parola veya API anahtarı istemez; eski build'ler de incelenebilir. Arşiv build'e ait olduğu için başka build'in raporu karışmaz | Jenkins REST API; çalışma klasöründeki raporlar | Jenkins başka bir makinede olsaydı çalışmazdı. |
| Kalan aşama | Başarısız build'de çalışan son aşama | Declarative hatta bir aşama kalınca sonrakiler atlanır | Modelin günlükten bulması | Paralel aşama kullanılırsa kural değişmeli. |
| Hata satırları | Maven `[ERROR]` yazdıysa yalnızca onlar, yoksa genel hata kalıpları; en fazla 12 satır, özet en fazla 40 satır. Kesilen satır sayısı yazılır | Entegrasyon testleri veritabanının reddettiği işlemleri bilerek dener; günlükteki o hatalar yanıltırdı | Bütün günlüğü modele vermek | Kalıba uymayan hata "tanınan bir hata satırı yok" diye görünür. |
| Konteyner günlüğü | Yalnızca Jenkins içinde ve Run aşaması çalıştıysa; yalnızca API'nin, build başladıktan sonraki ERROR satırları | Önceki build'in hatası karışmasın | Bütün konteynerlerin günlüğü | Eski build'lerde konteyner günlüğü yoktur. |
| Modelin yeri | Yalnızca yeşil olmayan build'de tek çağrı (en fazla 150 sn, 512 token). Yalnızca gizlenmiş özeti görür; cevap "AI yorumu, doğrulanmadı" başlığında | Kesin bilgi modele bağlı kalmasın; yeşil build'de açıklanacak hata yok | Her build'de çağırmak | Model kaynak kodu görmediği için yalnızca günlüğe yansıyan nedeni bulabilir (#24). |
| Gizleme | Önce Jenkins'ten gelen parolaların kendisi, sonra kalıplar: JWT, `Bearer`/`Basic`, bcrypt, `password=`, adres içindeki parola, GitHub token'ı. Satır önce gizlenir, sonra kesilir | Jenkins yalnızca konsolu gizler, dosyayı gizlemez. Yarısı kesilmiş parola tanınamazdı | Yalnızca kalıplar | Bilinmeyen biçimdeki yeni bir gizli değer kalıba uymayabilir. |
| Build sonucu | En sondaki `post { always }`, `catchError(buildResult: 'SUCCESS')` içinde | 6c'nin arızası uygulama hatası değildir | Ayrı aşama | Rapor oluşmazsa bunu yalnızca konsoldaki "6c raporu oluşmadı" satırı söyler. |
| Süre sınırı | 5 dk, betiğin içinde (`signal.alarm`) | **Jenkins'in `timeout` adımı `catchError` içinde bile yeşil build'i `ABORTED` yaptı** (geçici Jenkins'te görüldü) | Plandaki `timeout(time: 5)` adımı | Sınır aşılırsa o build'in raporu yoktur. |

### Kanıt: teşhis

Beklenen nedenler model çalıştırılmadan önce yazıldı (ilk dördü 28.12'de, klon hatası 29.12'de). Her kayıtta model bir kez çalıştırıldı; puandan sonra prompt değiştirilmedi. Puan elle verildi. Raporların değiştirilmemiş kopyaları: `docs/ajan-raporlari/6c/`.

| Kayıt | Kesin bilgi (Python) | Beklenen neden | Modelin söylediği | Puan |
|---|---|---|---|---|
| `ydg-itops-manager` #24 | Doğru: E2E Test kaldı, `TicketE2ETest.k1`, `E2ETestBase.type:97` | `type()` öğeyi beklemeden arıyordu, kutu geç geldi | Öğe yok; test verisi veya ortam ayarı eksik olabilir | **Yanlış** (yer olarak `type()` çağrısını gösterdi, beklemeyi hiç söylemedi) |
| `ydg-hata-denemesi` #1 | Doğru: Unit Test kaldı, `PasswordPolicyTest`'te 2 test | `PasswordPolicy`'de `<` yerine `<=`; 8 karakter reddedildi | `PasswordPolicy.validate` kuralı yanlış uyguluyor | **Kısmen** (sınıf doğru; sınır hatasını bulmadı, "8 karakterden fazla bir parola" dedi, oysa tam 8) |
| `ydg-itops-manager` #15 | Doğru: Run kaldı, son komut `docker compose down -v` | Docker çalışmıyordu | Docker çalışmıyor olabilir, socket dosyası yok | **Doğru** |
| `ydg-itops-manager` #32 | Doğru: 7 aşama geçti, 43 test | Hata yok | Model çağrılmadı | Beklendiği gibi |
| Klonda gerçek 500 | Doğru: AI Agent Test kaldı; API günlüğünden `AssetService.addLocation:265`, `No value present` | Konumu olmayan cihazda boş `Optional` açılıyor (`orElse(null)` → `orElseThrow()`) | `AssetService` 265. satırda boş bir `Optional` | **Doğru** |

**Sonuç:** Python'un çıkardığı bilgi 5/5 doğru; model 4 yorumun 2'sinde doğru, 1'inde kısmen doğru, 1'inde yanlış. Neden günlükte açıkça yazıyorsa model onu Türkçe anlatıyor; koda bakmak gerekiyorsa bulamıyor. Rapora bu yüzden önce "Kesin bilgi" bölümünden bakılır.

### Kanıt: gizleme ve arıza (sahte değerlerle; teşhis kanıtı sayılmaz)

- 16 sahte gizli değerin (3 parola, JWT, `Bearer`, `Basic`, `password=`, JSON, bcrypt, adres içi parola, GitHub token'ı, `X-Api-Key` ve benzerleri) hepsi `****` oldu; 4 zararsız satır (ör. `shouldAcceptPasswordInsideLimits:26`) bozulmadı. #15'in kopyasına sahte parola konunca raporda ve konsolda görünmedi.
- Model çağrısı yedi arızayla denendi (Ollama kapalı, zaman aşımı, HTTP 500, bozuk JSON, kesik cevap, eksik alan, yanlış türde JSON): hiçbiri betiği düşürmedi, hepsinde neden döndü. Ollama kapalıyken bütün betik #15 ile çalıştırıldı: rapor kesin bilgiyle oluştu, yorum yerine "bağlanılamadı" yazdı.
- Jenkinsfile'daki `post` bloğu aynen alınıp geçici bir Jenkins'te (ayrı klasör, port 8099, sahte credential'lar) denendi:

| Durum | Build sonucu | Rapor |
|---|---|---|
| Yeşil | SUCCESS | Var |
| Yeşil, betik çöküyor | SUCCESS | Yok |
| Yeşil, betik süreyi aşıyor | SUCCESS (`timeout` adımıyla ABORTED oluyordu) | Yok |
| Kırmızı, betik çöküyor | FAILURE | Yok |
| Kırmızı, betik süreyi aşıyor | FAILURE | Yok |
| Kırmızı, API 500 (klon) | FAILURE | Var, API günlüğü ve AI yorumuyla |
