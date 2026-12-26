# AI Test Ajanı: Kararlar ve Gerekçeleri

Bu belge, AI test ajanı (Adım 6) için verilen her kararın nedenini, elenen seçenekleri ve kararın sınırını tutar.
Hocanın "neden bunu seçtiniz?" sorusunun cevabı buradadır. Kararlar Aysun'a aittir (26.12.2026); değişirse bu tablo güncellenir.

## Kararlar

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Dil | Python, yalnızca standart kütüphane (`urllib.request`, `xml.etree.ElementTree`, `subprocess`) | Ajan uygulamadan ayrı bir araç; kısa ve kolay okunur. Kurulum gerektirmez, Jenkins'te doğrudan `python3` ile çalışır. | Java (uygulamayla aynı dil ama ajan için fazla tören); Python + pip paketleri (LangChain, requests: kurulum ve sürüm yükü) | Ollama'ya HTTP isteği ve JSON elle kurulur; hazır ajan kütüphanelerinin kolaylıkları yok. |
| Model | **Ölçülecek.** Adaylar yerel Ollama'da `qwen3:4b-instruct` ve `gemma3:4b`; aynı görevde doğruluk, süre ve bellek ölçülüp seçilecek | Bilgisayarda 8 GB bellek var; 4B modeller sığar. Yerel model: kod dışarı gönderilmez, internet ve API anahtarı gerekmez. | Bulut modelleri (kod dışarı çıkar, anahtar gerekir); 7B ve üstü (8 GB'ta yavaş, bellek yetmeyebilir) | Küçük model yanlış veya eksik öneri yapabilir; bu yüzden pipeline kararını vermez (sonraki satır). |
| Kararı kim verir | Pipeline'ı **kurallar** durdurur; AI riski açıklar ve test önerir | Aynı kod için sonuç hep aynı olmalı. Model aynı girdiye farklı cevap verebilir; kırmızı/yeşil kararı ona bırakılırsa sunumda tekrarlanamaz. | Modelin "bu değişiklik riskli mi?" cevabıyla aşamayı durdurmak | AI'ın yorumu raporda bilgi olarak kalır; kuralların görmediği bir riski AI fark etse bile aşama kalmaz. |
| Kapsam | Kritik metotlar (aşağıdaki liste) ve yeni eklenen service metotları. Diğer testsiz metotlar raporda yalnızca **uyarı** | Test öncelikleriyle aynı: önce zimmet, iade, devir ve yetki. Her testsiz metodu hata saymak eski, düşük riskli kod yüzünden aşamayı hep kırmızı yapardı. | Tüm metotlarda kapsam eşiği (ör. %80) | Kritik listede olmayan eski bir metodun testi azalırsa yalnızca uyarı çıkar. |
| Ölçüm | JaCoCo **dal** kapsamı + git farkı | Dal kapsamı `if`/`else` kollarının ikisinin de denenip denenmediğini gösterir; satır kapsamı tek kolu denenen kodu da "kapsandı" sayar. Git farkı neyin yeni veya silinmiş olduğunu söyler. | Yalnızca satır kapsamı; PIT ile mutasyon testi (derste yok, yavaş) | E2E testleri ölçüme girmez (aşağıda). Kapsam testin **doğru** kontrol yaptığını değil, kodun **çalıştığını** gösterir. |
| Kural 1 | Git farkında silinen bir test dosyası veya test metodu varsa aşama kalır (E2E dahil) | Kapsam her silmeyi yakalamaz: örneğin `LoginLockTest` silinse bile `login` metodu `LoginApiTest`'te çalışmaya devam eder, kapsam düşmeyebilir. E2E testleri hiç kapsam üretmez. | Silmeyi yalnızca kapsam düşüşüyle yakalamaya çalışmak | Bilerek yapılan silme de kalır; sunumdan sonra kasıtlı silmeler için açıklamalı bir istisna gerekebilir. |
| Kural 2 | Git farkında yeni eklenen bir service metodu hiç test edilmemişse (birleşik raporda satır kapsamı 0) aşama kalır | Hocanın sunum denemesi: "yeni metot ekle". Yeni iş kuralı testsiz girmesin. | Yeni metodun kapsamı için yüzde eşiği | "Hiç çalışmamış" ölçülür; zayıf bir test bile kuralı geçirir (kalite AI raporunda yorumlanır). |
| Kural 3 | Kritik bir metodun dal kapsamı kayıtlı değerin altına düşerse aşama kalır | Bir test silinmeden içi boşaltılırsa veya kontrolü azaltılırsa Kural 1 yakalamaz; kapsam düşüşü yakalar. | Sabit bir eşik (%80): bugünkü değerlerin çoğu altında, aşama ilk günden kırmızı olurdu | Kayıtlı değer 6a'da dosyaya yazılır; kapsam bilerek artınca kayıt da güncellenmelidir. |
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
- **Açık boşluk:** `TicketService.create` hiçbir testte çalışmıyor; `TicketApiTest` talebi hazırlıkta doğrudan veritabanına yazıyor. `TicketE2ETest` talebi arayüzden açıyor, ama E2E ölçüme girmiyor. Kural 3 bu metotta düşüş yakalayamaz (0'ın altı yok); 6a raporunda uyarı olarak çıkmalı ve ileride bir API testiyle kapatılmalı.
- **Listede olmayan örnek:** `AssignmentService.acknowledge` (teslim onayı) hiçbir testte yok. Kritik listede olmadığı için 6a raporunda yalnızca uyarı olarak görünür. Listeye alınsa bile Kural 3 onu da yakalayamazdı (kayıtlı değer 0); bu yüzden kritik ama testsiz metotlar için önce test yazılmalıdır.
