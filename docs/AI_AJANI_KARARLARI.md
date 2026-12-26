# AI Test Ajanı: Kararlar ve Gerekçeleri

Bu belge, AI test ajanı (Adım 6) için verilen her kararın nedenini, elenen seçenekleri ve kararın sınırını tutar.
Hocanın "neden bunu seçtiniz?" sorusunun cevabı buradadır. Kararlar Aysun'a aittir (26.12.2026); değişirse bu tablo güncellenir.

## Kararlar

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Dil | Python, yalnızca standart kütüphane (`urllib.request`, `xml.etree.ElementTree`, `subprocess`) | Ajan uygulamadan ayrı bir araç; kısa ve kolay okunur. Kurulum gerektirmez, Jenkins'te doğrudan `python3` ile çalışır. | Java (uygulamayla aynı dil ama ajan için fazla tören); Python + pip paketleri (LangChain, requests: kurulum ve sürüm yükü) | Ollama'ya HTTP isteği ve JSON elle kurulur; hazır ajan kütüphanelerinin kolaylıkları yok. |
| Model | **`qwen3:4b-instruct`, 1. turun promptuyla (rol açıklaması yok)** (Aysun, 26.12). Ajanda cevap en fazla 2048 token; bozuk JSON gelirse modelin bölümü atlanır. Ayrıntı: `docs/model-karsilastirma/SONUC.md` ve `tur2/SONUC.md` | 1. tur (aynı prompt, sıcaklık 0, seed 42, JSON şeması, 3 metot × 3): önceden yazılan ölçütle qwen kazandı (uydurma 4, gemma 12; ikisi de sığdı, JSON 18/18). 2. tur (iki modele aynı rol açıklaması): qwen bir bozuk JSON ile elendi, kazanan gemma (uydurma 8, qwen 3). Ajan rol açıklamasız promptu kullanacağı için o koşulun sonucu, qwen, seçildi. Yerel model: kod dışarı çıkmaz. | `gemma3:4b` (daha çok kural buluyor, 12/22, ama uydurması qwen'in 2–3 katı ve kendi içinde çelişiyor); rol açıklamalı prompt (`create`'te az iyileştirdi, qwen'i döngüye soktu, 16 sn yavaşlattı); bulut ve 7B+ modeller | **İki model de zayıf:** qwen 22 kuralın 9'unu buldu; soğuk ilk cevap sonrakilerden farklı; `isEmployee()` gibi rol adlarını yanlış okuyabiliyor. Model çıktısı rapora doğrulanmamış öneri olarak girer, pipeline kararını vermez. |
| Kararı kim verir | Pipeline'ı **kurallar** durdurur; AI riski açıklar ve test önerir | Aynı kod için sonuç hep aynı olmalı. Model aynı girdiye farklı cevap verebilir; kırmızı/yeşil kararı ona bırakılırsa sunumda tekrarlanamaz. | Modelin "bu değişiklik riskli mi?" cevabıyla aşamayı durdurmak | AI'ın yorumu raporda bilgi olarak kalır; kuralların görmediği bir riski AI fark etse bile aşama kalmaz. |
| Kapsam | Kritik metotlar (aşağıdaki liste) ve yeni eklenen service metotları. Diğer testsiz metotlar raporda yalnızca **uyarı** | Test öncelikleriyle aynı: önce zimmet, iade, devir ve yetki. Her testsiz metodu hata saymak eski, düşük riskli kod yüzünden aşamayı hep kırmızı yapardı. | Tüm metotlarda kapsam eşiği (ör. %80) | Kritik listede olmayan eski bir metodun testi azalırsa yalnızca uyarı çıkar. |
| Ölçüm | JaCoCo **dal** kapsamı + git farkı | Dal kapsamı `if`/`else` kollarının ikisinin de denenip denenmediğini gösterir; satır kapsamı tek kolu denenen kodu da "kapsandı" sayar. Git farkı neyin yeni veya silinmiş olduğunu söyler. | Yalnızca satır kapsamı; PIT ile mutasyon testi (derste yok, yavaş) | E2E testleri ölçüme girmez (aşağıda). Kapsam testin **doğru** kontrol yaptığını değil, kodun **çalıştığını** gösterir. |
| Kural 1 | Git farkında **artık çalışmayan** bir test varsa aşama kalır (E2E dahil): silinmiş, yoruma alınmış veya `@Disabled` ile kapatılmış (metot ya da sınıf). Mesaj hangisi olduğunu söyler. Test dosyasındaki assert sayısı azaldıysa yalnızca uyarı verilir | Kapsam her silmeyi yakalamaz: örneğin `LoginLockTest` silinse bile `login` metodu `LoginApiTest`'te çalışmaya devam eder. Testi yoruma almak veya `@Disabled` eklemek de silmekle aynı sonucu verir: test koşmaz. Aramadan önce Java yorumları temizlenir; yoksa yorumdaki `@Test` hâlâ test sayılırdı. Assert azalması her zaman kötü değildir (iki kontrol birleştirilmiş olabilir); kararı kurala değil, sonraki parçada AI yorumuna bırakıldı. | Yalnızca gerçek silmeyi yakalamak (ilk sürüm); assert azalmasında da aşamayı durdurmak (yanlış alarm riski) | Test dosyasının yeniden adlandırılması yanlış alarm verir. Assert sayısı yalnızca `assert…(` çağrılarıyla sayılır; E2E'deki `wait.until` kontrolleri sayılmaz. |
| Kural 2 | Git farkında yeni eklenen bir service metodu hiç test edilmemişse (birleşik raporda satır kapsamı 0) aşama kalır | Hocanın sunum denemesi: "yeni metot ekle". Yeni iş kuralı testsiz girmesin. | Yeni metodun kapsamı için yüzde eşiği | "Hiç çalışmamış" ölçülür; zayıf bir test bile kuralı geçirir (kalite AI raporunda yorumlanır). |
| Kural 3 | Kritik bir metodun dal kapsamı kayıtlı değerin altına düşerse aşama kalır | Bir test silinmeden içi boşaltılırsa veya kontrolü azaltılırsa Kural 1 yakalamaz; kapsam düşüşü yakalar. | Sabit bir eşik (%80): bugünkü değerlerin çoğu altında, aşama ilk günden kırmızı olurdu | Kayıtlı değer 6a'da dosyaya yazılır; kapsam bilerek artınca kayıt da güncellenmelidir. |
| Kural 4 | Kritik bir metot hiç test edilmemişse (satır kapsamı 0) veya raporda yoksa aşama kalır | Kural 3 yalnızca düşüşü yakalar; 0'ın altına düşülemez. `TicketService.create` 0/18 ile hiç fark edilmeden kalırdı. Aysun'un kararı (26.12): testi hemen yazılmaz, önce ajan yakalasın. Raporda olmayan kritik metot (adı değişmiş veya silinmiş) de sessizce geçmesin. | Kritik ama testsiz metotları yalnızca uyarıyla geçmek; kayıtlı değere sabit bir alt sınır koymak | Bugün aşama bu kural yüzünden kırmızı; `TicketService.create` için test yazılınca yeşile döner. Zayıf bir test bile kuralı geçirir. |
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
| 2 | `TicketService.create` | Çalışan öncelik belirleyemez | 0/18 | 0/18 | **0/18 (%0)** |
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

