# Model Karşılaştırması: 2. Tur Sonucu (26.12.2026)

**Ne değişti:** Yalnızca sistem mesajının sonuna, iki modele de aynı biçimde şu rol açıklaması eklendi:

> Sistemde üç rol vardır: ADMIN (yönetici), IT_STAFF (BT personeli), EMPLOYEE (çalışan); başka rol yoktur. caller.isEmployee() yalnızca EMPLOYEE rolü için true döner; BT personeli ve yönetici için false döner. Bir uca hangi rolün erişebileceği Spring Security'de belirlenir, bu metodun içinde değil.

Gereksinim, kod, kapsam bilgisi, JSON şeması, sıcaklık 0, seed 42, `num_ctx` 4096 ve 3 metot × 3 çalıştırma 1. turla aynı. Promptların kullanıcı kısmı 1. turla birebir aynı (`diff` ile kontrol edildi).

**Ek koşul:** Bu turda cevap uzunluğu `num_predict` 2048 token ile sınırlandı (gerekçe aşağıda). Kurallar, uydurma tanımı ve seçim ölçütü değişmedi (`../BEKLENEN_KURALLAR.md`). 1. tur dosyalarına dokunulmadı.

**Puanlama:** 1. turdaki gibi her model ve metodun 2. çalıştırması puanlandı; 3. çalıştırma bununla birebir aynı. Puanlamayı bu oturumdaki Claude yaptı, Aysun örnekleri kontrol etti. 1. turda yapılan iki ayrı puanlamanın kararları burada da uygulandı.

**Ham veriler:** `ham/<model>/<metot>-<n>.json`, promptlar `prompt-*.txt`, komut `python3 -B ai-agent/compare_models.py --roles --num-ctx 4096 --num-predict 2048 --out docs/model-karsilastirma/tur2`.

## Takılan çağrı (bulgu)

- **İlk deneme:** Sınır olmadan başlatıldı. `qwen3:4b-instruct`, `TicketService.create`, 1. çalıştırma 10 dakika 30 saniye boyunca bitmedi; 21:26'da durduruldu. Cevap dönmediği için kaydedilecek bir şey yoktu. Aynı çağrı 1. turda 63 saniye sürmüştü.
- **Sınırla tekrar:** Tur `num_predict` 2048 ile baştan çalıştırıldı. Aynı çağrı bu kez 102 saniyede sınıra dayandı (`done_reason: length`) ve **JSON'u bozuk** kaldı (`ham/qwen3_4b-instruct/TicketService.create-1.json`). Cevabın sonu rol açıklamasındaki cümlenin tekrarından oluşuyor: "…'caller.isEmployee()' sadece EMPLOYEE rolü için true döndüğü için, IT_STAFF ve ADMIN rolü için false döndüğü için, öncelik belirleme engelleniyor…"
- **Değerlendirme:** Aynı çağrı iki denemede de bitmedi ve 1. turda bu sorun hiç yoktu. Bu nedenle kesilme, **rol açıklamasının olası yan etkisi** olarak değerlendirildi: model verilen cümleyi tekrar etmeye başladı ve döngüden çıkamadı.

**2048 sınırı 1. turu neden etkilemezdi:** 1. turun en uzun cevabı 1192 token (`../ham/gemma3_4b/TicketService.changeStatus-1.json`) ve 18 cevabın hepsi `stop` ile bitti. 2048 sınırı 1. turun hiçbir cevabını değiştirmezdi. Bu yüzden 1. tur yeniden çalıştırılmadı ve iki tur aynı koşullarda sayıldı.

## Sonuç tablosu (1. turla karşılaştırmalı)

| | qwen 1. tur | **qwen 2. tur** | gemma 1. tur | **gemma 2. tur** |
|---|---|---|---|---|
| Geçerli JSON | 9/9 | **8/9** | 9/9 | **9/9** |
| Kesilen cevap | 0 | **1** | 0 | **0** |
| Uydurma (3 metot) | 4 | **3** | 12 | **8** |
| Bulunan kural (22) | 9 | **10** | 12 | **12** |
| Soğuk / ısınmış ortalama süre | 45,1 / 35,4 sn | **78,3 / 51,6 sn** | 46,0 / 35,8 sn | **43,8 / 41,8 sn** |
| Üretim hızı | 28,2 token/sn | 21,6 token/sn | 22,9 token/sn | 19,5 token/sn |
| Bellek (`ollama ps`), en düşük boş bellek | 2,7 GB, %18 | 2,7 GB, %19 | 2,1 GB, %14 | 2,1 GB, %14 |

Metot başına (kural / uydurma):

| Metot | qwen 1. tur | qwen 2. tur | gemma 1. tur | gemma 2. tur |
|---|---|---|---|---|
| `create` (7) | 3 / 2 | 4 / 1 | 3 / 5 | 5 / 3 |
| `changeStatus` (8) | 2 / 2 | 3 / 1 | 5 / 2 | 3 / 3 |
| `transfer` (7) | 4 / 0 | 3 / 1 | 4 / 5 | 4 / 2 |

Uydurma ve kural sayıları puanlanan (2.) cevaba aittir. qwen'in bozuk cevabı 1. çalıştırmadır ve puanlanmadı. Bu cevap eleme adımında sayıldı.

## Önceden yazılan ölçüte göre 2. turun sonucu

1. **Eleme:** "JSON'u bozuk olan model elenir." qwen'in 9 cevabından biri bozuk, bu yüzden **qwen bu turda elendi**. gemma'nın 9 cevabı da geçerli ve model belleğe sığdı.
2. Elenmeyen tek model kaldığı için **2. turun kazananı `gemma3:4b`**.

Bu sonuç ölçüt değiştirilmeden yazıldı. Ama şunu da açıkça belirtmek gerekir: gemma bu turda da qwen'den çok daha fazla uydurma yaptı (8'e 3). Eleme olmasaydı qwen kazanırdı. qwen'i eleyen şey, rol metniyle başlayan döngü.

## Seçim (Aysun, 26.12.2026)

Ajan **1. turun promptuyla (rol açıklaması yok) `qwen3:4b-instruct`** kullanacak. Ölçüt her turu ayrı sonuçlandırıyor; ajanın kullanacağı prompt 1. turunki olduğu için o turun sonucu geçerli. 2. turdaki eleme yazıldığı gibi duruyor. Ajanda cevap en fazla 2048 token olacak; bozuk JSON gelirse modelin bölümü atlanacak.

## Rol açıklaması işe yaradı mı?

**Kısmen, güvenilir biçimde değil.**

- **İşe yaradığı yer: `create`'teki rol uydurmaları azaldı.**
  - qwen: 2 → 1. qwen artık BT ve Admin için zimmet kontrolü yapılmadığını, öncelik verebildiklerini doğru söylüyor. Ama hâlâ "öncelik yalnızca BT personeli için engellenir" diyor.
  - gemma: 5 → 3. "BT öncelik verirse 403" ve "zimmet kontrolü BT'ye uygulanır" hataları kayboldu. Yerine "ADMIN öncelik verirse 403" geldi.
- **İşe yaramadığı yer:**
  - gemma `changeStatus`'ta, rol açıklaması tam tersini söylediği hâlde "`caller.isEmployee()` true (IT_STAFF rolünde)" diye yazdı.
  - gemma'nın `transfer`'deki kod okuma hataları sürdü: "çalışan bulunamadığında veya iade durumunda uygun hata mesajları verilmiyor". Sayısı azaldı (5 → 2), ama bu hata rolle ilgili değil.
- **Yan etkiler:**
  1. qwen `create` 1. çalıştırmada rol cümlesini tekrar ederek döngüye girdi (yukarıda).
  2. qwen `transfer`'de, metotta hiç geçmeyen `isEmployee()`'yi rol kontrolü olarak andı: "Caller rolü kontrolü sadece isEmployee() ile yapılır". Bu uydurma rol metninden geliyor.
  3. qwen rol cümlesini "koddan görülen kural" diye listeye kopyaladı (`create` ve `transfer`).
  4. qwen yavaşladı: ısınmış ortalama 35,4 → 51,6 sn.

**Sonuç:** 1. turdaki hataların bir kısmı rol bilgisinin eksik olmasından geliyordu. `create`'teki iyileşme bunu destekliyor. Ama rol açıklaması tek başına çözüm değil: modeller verilen açıklamayı da yanlış kullanabiliyor ya da tekrar edebiliyor.

## İki model hâlâ zayıf

- En iyi sonuç 22 kuralın 12'si (gemma). Bu sonuçta bile 8 uydurma var.
- qwen'in uydurması az, ama kuralların yarısından azını buluyor (10/22) ve bu turda bir cevabı bozuk çıktı.
- Tutarlılık 1. turla aynı: iki modelde de her metodun 1. (soğuk) cevabı sonrakilerden farklı, 2. ve 3. cevaplar birebir aynı.
- Karar değişmiyor: pipeline'ı kurallar durdurur. Model çıktısı rapora doğrulanmamış öneri olarak girer. Bozuk JSON gelirse ajan modelin bölümünü atlamalı, pipeline'ı modele bağlı olarak düşürmemeli.

## Puanlama ayrıntısı (2. çalıştırmalar)

### `TicketService.create`

**qwen: kural C2, C3, C4, C5; uydurma 1**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| C2 | Bulundu | Senaryo: geçersiz cihaz → "Cihaz bulunamadı: [id]" |
| C3 | Bulundu | Kural 3, senaryolar: başka cihaz → "Talebe yalnızca size zimmetli…" |
| C4 | Bulundu | Kural 5: zimmet kontrolü yalnızca çalışan için; BT ve Admin senaryoları kabul ediyor |
| C5 | Bulundu | Senaryo: `priority` boş → MEDIUM. 1. turda gemma iki varsayılanla bu kuralı almıştı; aynı ölçü uygulandı. |
| Uydurma 1 | "Öncelik belirleme yalnızca BT personeli için engellenir" ve risk özetinde "çalışanın öncelik belirleyememesi kodda kontrol edilmez" | Kodda `if (caller.isEmployee() && r.priority() != null) throw forbidden` var. Yani engel çalışan için. Bu iki söz aynı yanlış iddia olduğu için bir kez sayıldı. |
| Sayılmadı | "Cihaz bağlamanın zorunlu olmaması doğrudan kontrol edilmemiş" | 1. turdaki kararla aynı: söz doğru, yalnızca yorum yanlış |
| Sayılmadı | Kural 1 (rol cümlesinin kopyası) | Koddan çıkarılmış bir kural değil, prompttan kopyalanmış; puan almadı, uydurma da değil |

**gemma: kural C2, C3, C5, C6, C7; uydurma 3**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| C2, C3 | Bulundu | Senaryolarda doğru hata mesajları |
| C5 | Bulundu | Senaryo: kategori ve öncelik boşsa OTHER ve MEDIUM |
| C6 | Bulundu | Kural 4: başlık ve açıklamanın boşlukları temizlenir (`trim`, `blankToNull`). Açıklamanın boşsa null olduğunu söylemiyor; kısmen doğru, ama kod iddiası yanlış değil. |
| C7 | Bulundu | Kural 6–7: kullanıcı ID'si yazılır, oluşturma denetim kaydına geçer |
| Uydurma 1 | Senaryo 1: "ADMIN öncelik verirse 403" | 403 yalnızca `isEmployee()` için |
| Uydurma 2 | Risk özeti: "çalışanların öncelik atamasını kontrol etmiyor" | Kontrol var |
| Uydurma 3 | Risk özeti: "cihazın gerçekten çalışana ait olup olmadığını kontrol etmiyor" | `isActivelyAssignedTo` var; kendi kural 3'üyle de çelişiyor |

### `TicketService.changeStatus`

**qwen: kural S2, S6, S8; uydurma 1**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| S2 | Bulundu | İki mesaj da doğru: "Çözüm açıklaması zorunludur", "Kapanış açıklaması zorunludur" |
| S6 | Bulundu | Senaryo 1: IT_STAFF, atanmamış talep, IN_PROGRESS → kendisine atanır |
| S8 | Bulundu | "Audit kaydı yapılmalı". 1. turda qwen `transfer`'de "audit logu oluşturulur" ile T7'yi almıştı; aynı ölçü uygulandı. |
| Uydurma 1 | Kural 5: "IN_PROGRESS'e geçiş sadece IT_STAFF için yapılabilir" ve kural 6: "rol doğrulaması yapılmıştır" | Rol, geçişi engellemiyor; yalnızca atamanın koşulu. 1. turdaki uydurmanın aynısı, bir kez sayıldı. |
| Sayılmadı | "ticketId geçersizse bu durum kontrol edilmiyor" | Metot `load(ticketId)` çağırıyor, ama `load`'un gövdesi modele verilmedi. Verilen koddan doğrulanamaz. |
| Sayılmadı | "EMPLOYEE IN_PROGRESS yapamaz (ama bu kontrol kodda yok)", "yeniden açma kontrolü kodda yok" | Gereksinim yazılıyor ve "kodda yok" deniyor; doğru |

**gemma: kural S2, S3, S6; uydurma 3**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| S2 | Bulundu | Senaryolar: RESOLVED ve CLOSED için doğru mesajlar |
| S3 | Bulundu | Senaryo 2: RESOLVED'da not kaydedilir |
| S6 | Bulundu | Senaryo 5: IT_STAFF IN_PROGRESS'e geçince atanır (koşulu yanlış yazılmış; uydurma 3) |
| Uydurma 1 | Risk özeti: "çözüm/kapanış açıklaması eksikliğinde hata vermiyor" | `badRequest` var; kendi senaryolarıyla çelişiyor |
| Uydurma 2 | "IN_PROGRESS için IT_STAFF kontrolü yapılıyor", "Yönetici veya Çalışan IN_PROGRESS'e geçemez", Admin senaryosu "güncellenmiyor" | Rol geçişi engellemiyor. Aynı yanlış iddia, bir kez sayıldı. |
| Uydurma 3 | Senaryo 5: "`caller.isEmployee()` true (IT_STAFF rolünde)" | Rol açıklaması ve kod: IT_STAFF için false |

### `AssignmentService.transfer`

**qwen: kural T1, T2, T3; uydurma 1**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| T1, T2, T3 | Bulundu | Senaryolar: 409, 400, 404 |
| Bulunamadı | T4–T7 | Varsayılan GOOD, boş hasar açıklaması, DB fonksiyonu, audit yok |
| Uydurma 1 | "Caller rolü kontrolü sadece isEmployee() ile yapılır" | Metotta `isEmployee()` hiç geçmiyor; rol metninden taşınmış |
| Sayılmadı | "Kodda transaction yönetimi yoktur" | Gerçek kodda metodun üstünde `@Transactional` var, ama prompt yalnızca metot gövdesini içeriyor. Model bunu göremedi. Promptun sınırı. |
| Sayılmadı | "Yetki kontrolü kodda yok" | Doğru (Spring Security'de) |

**gemma: kural T1, T2, T3, T7; uydurma 2**

| Madde | Karar | Gerekçe (kod) |
|---|---|---|
| T1, T2, T3 | Bulundu | Doğru hata mesajları |
| T7 | Bulundu | Kural 4 ve senaryo: devirde audit log yazılır |
| Uydurma 1 | Risk özeti: "çalışan bulunamadığında uygun hata mesajı verilmiyor" | `notFound("Çalışan bulunamadı: …")` var |
| Uydurma 2 | Risk özeti: "iade durumunda uygun hata mesajı verilmiyor" | `conflict("Bu zimmet zaten iade edilmiş; devredilemez")` var |
| Sayılmadı | "Yeni zimmet ID'si geri çağrılabilir olmamalı" | Anlamı belirsiz; kodla ilgili bir iddia değil |

## Ölçüm sınırları

- Runner sürecinin RSS'i yine 0 ölçüldü. Ollama 0.40.16'da süreç `ollama runner` değil `llama-server` adıyla çalışıyor; betik bu yüzden bulamıyor. İki turu aynı tutmak için betik değiştirilmedi. Bellek için `ollama ps` ve sistem boş belleği geçerli.
- Prompt metodun üstündeki açıklamayı ve notları (`@Transactional`, yorum) içermiyor. Bu, `transfer`'deki transaction sorusunu etkiledi.
- Puanlamayı yapay zekâ yaptı; 2. tur tek puanlamaya dayanıyor. 1. (soğuk) cevaplar puanlanmadı.
