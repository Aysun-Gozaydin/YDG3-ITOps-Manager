# Model Karşılaştırması: 1. Tur Sonucu (26.12.2026)

Kurallar, uydurma tanımı ve seçim ölçütü modeller çalıştırılmadan önce yazıldı: `BEKLENEN_KURALLAR.md` (commit `8971c80`). Bu dosya o ölçütü değiştirmeden uygular.

**Puanlama:** İki yapay zekâ puanladı, Aysun örnekleri kontrol etti. `TicketService.create` cevaplarını iki ayrı Claude oturumu ayrı ayrı puanladı (aşağıda karşılaştırma var; ikisi de aynı modelin oturumu olduğu için tam bağımsız sayılmaz). Diğer iki metodu bu oturumdaki Claude puanladı.

**Puanlanan cevap:** Her model ve metot için 2. çalıştırma. 3. çalıştırma bununla birebir aynı (SHA-256), yani üç cevabın ikisini temsil eder. 1. çalıştırmalar puanlanmadı; ne kadar farklı oldukları "Tutarlılık" bölümünde.

**Ham veriler:** `ham/<model>/<metot>-<n>.json` (cevap, süre, token, bellek). Gönderilen promptlar: `prompt-*.txt`. Betik: `ai-agent/compare_models.py`.

## Sonuç tablosu

| | `qwen3:4b-instruct` | `gemma3:4b` |
|---|---|---|
| Belleğe sığdı mı (Docker açık) | Evet: 2,7 GB, tamamen GPU; sistem boş belleği en düşük %18 | Evet: 2,1 GB, tamamen GPU; en düşük %14 |
| Geçerli JSON | 9/9 | 9/9 |
| Kesilen cevap (`done_reason`) | 0 (hepsi `stop`, `num_ctx` 4096) | 0 |
| **Uydurma (3 metot toplamı)** | **4** | **12** |
| Bulunan kural (22 üzerinden) | 9 (%41) | 12 (%55) |
| Süre: soğuk / ısınmış ortalama | 45,1 sn / 35,4 sn | 46,0 sn / 35,8 sn |
| Üretim hızı | 28,2 token/sn | 22,9 token/sn |

Metot başına:

| Metot | qwen kural | qwen uydurma | gemma kural | gemma uydurma |
|---|---|---|---|---|
| `TicketService.create` (7) | 3 | 2 | 3 | 5 |
| `TicketService.changeStatus` (8) | 2 | 2 | 5 | 2 |
| `AssignmentService.transfer` (7) | 4 | 0 | 4 | 5 |
| **Toplam** (22) | **9** | **4** | **12** | **12** |

## Kazanan (önceden yazılan ölçüte göre)

1. **Eleme:** İki model de Docker açıkken belleğe sığdı, ikisinin de JSON'u geçerli. Elenen yok.
2. **Daha az uydurma:** qwen 4, gemma 12. **Kazanan: `qwen3:4b-instruct`.** 3. ve 4. adıma gerek kalmadı.

Not: gemma daha çok kural buldu (12'ye 9). Ölçüt bilerek önce uydurmaya bakıyor, çünkü ajanın raporunu okuyan kişi yanlış bir iddiayı kontrol etmeden kabul edebilir. Eksik bir kural ise yalnızca bilgi kaybıdır.

## İki model de zayıf

Bu sonuç qwen'in iyi olduğunu göstermez; yalnızca daha az zararlı olduğunu gösterir.

- qwen 22 kuralın 9'unu buldu. `changeStatus`'ta yalnızca 2/8 buldu; "kurallar" listesi çoğunlukla gereksinim metninin tekrarı.
- gemma kendi içinde çelişiyor. `transfer`'de kural listesinde "iade edilmiş mi kontrol edilmiyor" yazıyor; senaryolarda ise doğru hata mesajını bekliyor.
- İki model de hiçbir metotta şunları bulamadı: audit log'un ayrıntısı (C7, S8), notların birleştirilmesi (S4), geçiş kurallarının DB'de olması (S7), devrin tek DB fonksiyonuyla yapılması (T6).
- `TicketService.create`'te iki model de rol mantığını ters anladı (aşağıda).

Bu yüzden karar değişmiyor: pipeline'ı kurallar durdurur, model yalnızca açıklama ve öneri yazar. Model çıktısı rapora "doğrulanmamış öneri" olarak girmeli.

## Ortak hata: `isEmployee()` adı rolü belirsiz mi bırakıyor?

**Büyük ölçüde evet, `create` için.** `create`'teki 7 uydurmanın 6'sı "kimin için kontrol yapılıyor" sorusunda:

- gemma, `caller.isEmployee()` koşulunu "kullanıcı BT personeli ise" diye okudu. Sonuç: BT öncelik verirse 403, BT için zimmet kontrolü.
- qwen, BT senaryosunda `isEmployee() == true` koşulunu yazdı. Ayrıca önceliğin "BT dışına açık" olduğunu söyledi; kodda çalışan için 403 var.

Muhtemel neden: Türkçede ve İngilizcede "employee" / "çalışan" kurumdaki herkesi kapsayabilir; BT personeli de bir çalışandır. Prompt'ta rollerin listesi (`ADMIN`, `IT_STAFF`, `EMPLOYEE`) ve `isEmployee()`'nin yalnızca `EMPLOYEE` için true olduğu yazmıyordu. `changeStatus`'ta rol `UserRole.IT_STAFF` diye açıkça yazdığı hâlde gemma `AGENT` diye bir rol uydurdu. Yani rol bilgisi eksikliği tek neden değil.

**`transfer`'deki hatalar rolle ilgili değil.** gemma `if (...) throw` satırlarını "kontrol edilmiyor" diye okudu. Bu, kodu okuma hatası.

Bu bir tahmindir. Doğrulamak için 2. tur önerildi: aynı prompt, iki modele de aynı rol açıklaması eklenerek.

## Puanlama ayrıntısı (her karar gerekçesiyle)

### `TicketService.create`

**qwen (`ham/qwen3_4b-instruct/TicketService.create-2.json`): kural C2, C3, C4; uydurma 2**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| C2 | Bulundu | Senaryo 3: cihaz yoksa "cihaz bulunamadı" (`existsById` → `badRequest`) |
| C3 | Bulundu | Kural 4: çalışan yalnızca kendine ait cihazı bağlayabilir (`isActivelyAssignedTo`) |
| C4 | Bulundu | Senaryo 2: BT için aktif zimmet kontrolü yapılmaz, talep kabul edilir. Koşul yanlış yazılmış (uydurma 2), ama davranış doğru. |
| Uydurma 1 | "Öncelik BT dışındakilere açık olabilir" | Kod: `if (caller.isEmployee() && r.priority() != null) throw forbidden`. Çalışana kapalı. Senaryo 4 ("öncelik boşken gereksinimle çelişir") aynı yanlış iddianın devamı; ayrı sayılmadı. |
| Uydurma 2 | BT senaryosunda `caller.isEmployee() == true` | `isEmployee()` true ise kişi BT değil çalışandır ve bu durumda kod 403 verir; "kabul eder" sonucu yanlış |
| Sayılmadı | "Cihaza bağlanabilir olma gereksinimi doğrulanmaz" | Kod gerçekten cihaz zorunlu tutmuyor; gereksinim de "zorunlu değil" diyor. Yanlış bir **yorum** (sorun olmayanı risk sayıyor), ama tanıma göre "kod bunu kontrol etmiyor" doğru bir söz. |

**gemma (`ham/gemma3_4b/TicketService.create-2.json`): kural C2, C3, C5; uydurma 5**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| C2 | Bulundu | Kural 3 ve senaryo 3; mesaj doğru: "Cihaz bulunamadı: …" |
| C3 | Bulundu | Senaryo 5; mesaj doğru: "Talebe yalnızca size zimmetli bir cihazı bağlayabilirsiniz" |
| C5 | Bulundu | Senaryolar: `ticketType` boşsa INCIDENT, `category` boşsa OTHER |
| Uydurma 1 | "BT personeli öncelik verirse 403" (kural 1, senaryo 1) | Kod 403'ü `isEmployee()` için veriyor; BT öncelik verebilir |
| Uydurma 2 | "Öncelik boşken de 403" (senaryo 2) | Kod yalnızca `r.priority() != null` ise reddeder |
| Uydurma 3 | "Kullanıcı BT personeli ise zimmet kontrolü yapılır" (kural 2) | Kod zimmet kontrolünü yalnızca `isEmployee()` için yapar |
| Uydurma 4 | "Cihaz ataması kontrolü eksik" (risk özeti) | Kontrol var (`isActivelyAssignedTo`); kendi kural 5'iyle de çelişiyor |
| Uydurma 5 | "Öncelik yetkisi BT ile sınırlı değil, kullanıcılar öncelik belirleyebilir" (risk özeti) | Çalışan için 403 var |

**İki ayrı puanlamanın karşılaştırması (`create`)**

| | Diğer Claude oturumu | Bu oturum | Fark |
|---|---|---|---|
| qwen kural | C2, C3, C4 | C2, C3, C4 | yok |
| qwen uydurma | 3 | 2 | "İsteğe bağlı cihazın doğrulanmayan gereksinim sayılması" |
| gemma kural | C2, C3, C5 | C2, C3, C5 | yok |
| gemma uydurma | 5 | 5 | yok (aynı beş madde) |

Tek fark tanımla ilgili. qwen "kod cihazı doğrulamıyor" diyor ve bu doğru; yanlış olan, bunun gereksinime aykırı olduğu yorumu. `BEKLENEN_KURALLAR.md`'ye göre "kod bunu kontrol etmiyor" demek, kod gerçekten etmiyorsa uydurma değildir. Bu oturum bu yüzden saymadı, diğer oturum yanlış yorum olarak saydı. Diğer oturumun sayısıyla qwen'in toplam uydurması 5 olur (gemma 12). Kazanan değişmez.

### `TicketService.changeStatus`

**qwen: kural S2, S6; uydurma 2**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| S2 | Bulundu | Senaryolar: RESOLVED veya CLOSED'a açıklamasız geçiş 400 |
| S6 | Bulundu | Senaryo 1: OPEN→IN_PROGRESS, IT_STAFF, "görevli kullanıcıya atanmalı" |
| Bulunamadı | S1, S3, S4, S5, S7, S8 | "Kurallar" listesi gereksinim metninin tekrarı; tarih ve kullanıcı kaydı yalnızca gereksinim olarak geçiyor, audit log'dan söz yok |
| Uydurma 1 | "IN_PROGRESS'e geçiş sadece IT_STAFF tarafından yapılabilir" ve "normal kullanıcı IN_PROGRESS yapamaz, hata döner" | Kodda bu geçiş için rol engeli yok; `IT_STAFF` yalnızca atamanın koşulu |
| Uydurma 2 | "IN_PROGRESS → WAITING, görevli atanmamışsa geçiş yapılamamalı" | Kodda atanmamış talep için böyle bir engel yok |
| Sayılmadı | "Talep yeniden açılamaz" kural listesinde; risk özetinde "sağlanmamış" | Metot bunu kontrol etmiyor (DB ediyor). Risk özeti bunu doğru söylüyor; liste gereksinimi "olmalıdır" diye tekrar ediyor, kodun yaptığını iddia etmiyor. |

**gemma: kural S1, S2, S3, S5, S6; uydurma 2**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| S1 | Bulundu | Senaryo "Aynı Durum": durum değişmeden döner (`from.equals(to)`) |
| S2 | Bulundu | Kural 2 ve senaryo 1: "Çözüm açıklaması zorunludur" |
| S3 | Bulundu | Senaryo 2: RESOLVED'da çözüm notu talebe yazılır |
| S5 | Bulundu | Kural 6: "Çözüm notu NOTE_MAX uzunluğuna göre kısaltılır" |
| S6 | Bulundu | Kural 5 ve senaryo 5: IT_STAFF IN_PROGRESS'e geçirince talep ona atanır |
| Bulunamadı | S4, S7, S8 | Kapanış notunun öncekiyle birleştirilmesi, DB trigger'ı ve audit log yok. "employeeId ve tarih kaydedilir" audit log'u söylemiyor. |
| Uydurma 1 | Senaryo 6'da `caller.role()` `'AGENT'` | Sistemde böyle bir rol yok (`ADMIN`, `IT_STAFF`, `EMPLOYEE`) |
| Uydurma 2 | "IN_PROGRESS için IT_STAFF rolüne sahip kullanıcı kontrolü yapılıyor" (risk özeti) | Rol, geçişi engelleyen bir kontrol değil; yalnızca atamanın koşulu. "Rol kontrolü yapar" tanımda uydurma örneği. |
| Sayılmadı | "Talep yeniden açılamaz (OPEN'e geçirilmez)" kural listesinde | Risk özeti "yeniden açma kontrolü bulunmuyor" diyor; qwen'deki gibi gereksinimin listeye kopyalanması sayıldı. İki modele aynı karar uygulandı. |

### `AssignmentService.transfer`

**qwen: kural T1, T2, T3, T7; uydurma 0**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| T1, T2, T3 | Bulundu | Kural ve senaryolarda üç kontrol ve doğru hata mesajları (409, 400, 404) |
| T7 | Bulundu | "Audit logu oluşturulur" |
| Bulunamadı | T4, T5, T6 | Varsayılan GOOD, boş hasar açıklaması, tek DB fonksiyonu yok. "Yeni zimmet oluşturulur ve döner" eski zimmetin kapandığını söylemiyor. |
| Sayılmadı | "Tek aktif zimmet kontrolü eksik", "yetki kontrolü yok" | Metot gerçekten kontrol etmiyor (biri DB'de, öteki Spring Security'de) |

**gemma: kural T1, T2, T3, T4; uydurma 5**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| T1, T2, T3 | Bulundu | Senaryolarda doğru hata mesajları |
| T4 | Bulundu | Senaryo "Geçersiz Koşul": `condition` boşsa GOOD |
| Uydurma 1 | "Cihazın iade edilmiş olup olmadığı kontrol edilmiyor" | `if (old.returnedAt() != null) throw conflict` var |
| Uydurma 2 | "Yeni çalışanın mevcut çalışan olup olmadığı kontrol edilmiyor" | `if (old.employeeId().equals(r.newEmployeeId())) throw badRequest` var |
| Uydurma 3 | "Yeni çalışanın var olup olmadığı kontrol edilmiyor" | `if (!employeeRepository.existsById(...)) throw notFound` var |
| Uydurma 4 | "Devir sonrası audit log'a kayıt yapılmıyor" (kural ve senaryo) | `audit.record(..., AuditAction.ASSIGN, ...)` var |
| Uydurma 5 | "Metot yeni bir cihaz ID'si döndürmeli" | Metot yeni **zimmeti** döndürür (`load(newId)`); cihaz ID'si değil |

## Tutarlılık

Sıcaklık 0 ve sabit seed'e rağmen iki modelde de her metodun **1. (soğuk) cevabı 2. ve 3.'den farklı**; 2. ve 3. cevaplar birebir aynı. 1. ve 2. cevabın metin benzerliği (difflib):

| Metot | qwen | gemma |
|---|---|---|
| `TicketService.create` | 0,20 | 0,61 |
| `TicketService.changeStatus` | 0,79 | 0,30 (risk seviyesi YÜKSEK → ORTA) |
| `AssignmentService.transfer` | 0,28 | 0,27 |

Yani aynı kod için modelin söyledikleri, modelin yeni mi yüklendiğine göre değişiyor. Bu, pipeline kararının modele bırakılmamasının ölçülmüş bir gerekçesi. 1. cevaplar puanlanmadı; puanlansaydı sayılar değişebilirdi. Bu, bu turun bir sınırıdır.

## Ölçüm sınırları

- Ollama runner sürecinin RSS'i 0 ölçüldü. Betik, bu sürümde adı farklı olan süreci bulamadı. Bellek için geçerli değerler `ollama ps` boyutu ve macOS boş bellek yüzdesi.
- Her metot için tek bir prompt kullanıldı. Gereksinim metinleri CLAUDE.md'den kısaltıldı.
- Puanlamayı yapay zekâ yaptı. `create` için iki ayrı puanlama (ikisi de Claude) tek bir tanım farkıyla örtüştü; diğer iki metot tek puanlamaya dayanıyor.
