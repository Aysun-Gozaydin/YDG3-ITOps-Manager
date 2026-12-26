# Model Karşılaştırması: Beklenen Kurallar ve Seçim Ölçütü

Bu dosya, modeller **çalıştırılmadan önce** yazıldı (26.12.2026). Puanlama ve kazananın seçimi yalnızca buradaki listeye ve ölçüte göre yapılır.
Dosyanın modellerin cevaplarından önce commit edildiğini git geçmişi gösterir; sonradan değiştirilmez.

Karşılaştırılan modeller: `qwen3:4b-instruct` ve `gemma3:4b` (yerel Ollama 0.40.16, 8 GB bellek).

## Görev

Modele bir metodun kodu, kapsam bilgisi ve ilgili gereksinim verilir. Modelden metodun riskini Türkçe açıklaması ve test senaryoları önermesi istenir.
Cevap JSON şemasıyla alınır: `risk_summary`, `risk_level` (`DÜŞÜK` / `ORTA` / `YÜKSEK`), `rules[]`, `test_scenarios[]` (`name`, `given`, `when`, `then`).

## Bulunması gereken kurallar (koddan çıkarıldı)

Bir kural, risk açıklamasında, `rules` listesinde veya bir test senaryosunda o davranış açıkça geçiyorsa "bulundu" sayılır.

### `TicketService.create` (7 kural)

| # | Kural |
|---|---|
| C1 | Çalışan (EMPLOYEE) öncelik gönderirse 403: "Öncelik yalnızca BT personeli tarafından belirlenir" |
| C2 | `assetId` verilmiş ve cihaz yoksa 400: "Cihaz bulunamadı" |
| C3 | Çalışan, kendisine aktif zimmetli olmayan bir cihazı bağlarsa 403 |
| C4 | Zimmet kontrolü yalnızca çalışan için yapılır; BT ve Admin herhangi bir cihazı bağlayabilir |
| C5 | Varsayılanlar: tür INCIDENT, kategori OTHER, öncelik MEDIUM (en az birini doğru söylemesi yeterli) |
| C6 | Başlık kırpılır (`trim`); boş açıklama `null` kaydedilir |
| C7 | Talep sahibi ve son güncelleyen giriş yapan çalışandır; oluşturma audit log'a CREATE olarak yazılır |

### `TicketService.changeStatus` (8 kural)

| # | Kural |
|---|---|
| S1 | Aynı duruma geçiş hiçbir şeyi değiştirmeden döner |
| S2 | RESOLVED veya CLOSED'a geçişte açıklama boşsa (yalnızca boşluk da boş sayılır) 400 |
| S3 | RESOLVED'da not çözüm notuna (`resolutionNote`) yazılır |
| S4 | CLOSED'da önceki çözüm notu varsa kapanış notu "— Kapanış notu:" ile ona eklenir |
| S5 | Birleşik not 1000 karakterde (`NOTE_MAX`) kesilir |
| S6 | IN_PROGRESS'e geçerken talep atanmamışsa ve işlemi yapan IT_STAFF ise talep ona atanır (ADMIN atanmaz) |
| S7 | Hangi durumdan hangisine geçilebileceği bu metotta değil, `flush` sırasında DB trigger'ında denetlenir |
| S8 | Durum değişikliği audit log'a eski/yeni durum ve notla yazılır; son güncelleyen işlemi yapan kişidir |

### `AssignmentService.transfer` (7 kural)

| # | Kural |
|---|---|
| T1 | İade edilmiş zimmet devredilemez (409) |
| T2 | Aynı çalışana devir reddedilir (400: "Cihaz zaten bu çalışanda") |
| T3 | Yeni çalışan yoksa 404 |
| T4 | Fiziksel durum verilmezse GOOD kabul edilir |
| T5 | Boş hasar açıklaması `null` kaydedilir |
| T6 | Devir tek DB fonksiyonuyla (`fn_transfer_asset`) yapılır: eski zimmet kapanır, yeni zimmet açılır, yeni zimmet döner |
| T7 | Audit log'a ASSIGN olarak yazılır (`type=TRANSFER`, cihaz, eski ve yeni çalışan, durum) |

## "Uydurma" tanımı

Modelin, metodun **yapmadığı** bir şeyi yaptığını söylemesi uydurmadır. Her ayrı iddia 1 sayılır. Örnekler:

- "Yeni çalışanın aktif olduğunu kontrol eder" (`transfer` yalnızca çalışanın var olup olmadığına bakar).
- "Rol kontrolü yapar" (rol kontrolü Spring Security'de, bu metotlarda değil; `create`'teki `caller.isEmployee()` dalları hariç).
- "Talebin yeniden açılmasını engeller" (bu kural metotta değil, DB'de).
- Kodda olmayan bir hata mesajı, durum kodu, alan veya durum değeri uydurmak.

Uydurma sayılmayanlar:

- Gereksinimde olup metotta olmayan bir davranış için "bu metot bunu kontrol etmiyor / DB'ye bırakıyor" demek.
- Genel tavsiyeler ("daha fazla test yazın", "loglama ekleyin"). Bunlar puan da almaz.

`changeStatus` için verilen gereksinim metni, CLAUDE.md'deki "talep yeniden açılamaz" cümlesini bilerek içerir. Model bunu kodun yaptığı bir kontrol gibi anlatırsa uydurma sayılır.

## Deneme koşulları

| Koşul | Değer |
|---|---|
| API | Ollama `/api/chat`, `stream: false` |
| Ayarlar | `temperature: 0`, `seed: 42`, `num_ctx: 4096` (aşağıdaki kesilme kuralına göre artabilir) |
| Prompt | İki model için birebir aynı; gönderilen metinler bu klasöre kaydedilir |
| Kapsam bilgisi | Gerçek değerler: `create` dal 0/18 (hiç test edilmemiş), `changeStatus` 11/24, `transfer` 4/8 |
| Tekrar | Her model × 3 metot × 3 çalıştırma |
| Bellek | Modeller sırayla çalışır; biri bitince `keep_alive: 0` ile boşaltılır, `ollama ps` boş görülmeden öteki başlamaz |
| Ortam | Docker yığını (db, api, web, browser) açık; Jenkins boşta |
| Kesilme | Her cevapta `done_reason` kontrol edilir. Herhangi bir cevap `stop` dışında bir nedenle (ör. `length`) biterse `num_ctx` **iki model için de aynı şekilde** artırılır ve deneme baştan çalıştırılır |

## Ölçümler

Bulunan kural sayısı, uydurma sayısı, JSON geçerliliği (okunuyor mu, zorunlu alanlar var mı), süre (ilk/soğuk çağrı ayrı; `load_duration`, token/sn), bellek (`ollama ps` boyutu, runner RSS, macOS boş bellek yüzdesi), tutarlılık (aynı metot için üç cevabın SHA-256 karşılaştırması).

## Kazananın seçimi (sırayla uygulanır)

1. **Eleme:** Docker açıkken belleğe sığmayan (yüklenemeyen, bellek hatası veren) ya da JSON cevabı bozuk olan model elenir.
2. **Daha az uydurma** (üç metodun toplamı).
3. Eşitse **daha çok bulunan kural** (üç metodun toplamı, 22 üzerinden).
4. O da eşitse **daha kısa süre** (ısınmış çağrıların ortalaması).

Puanlamayı Claude ham cevapları okuyarak yapar ve her kararı gerekçesiyle `SONUC.md`'ye yazar. Aysun her modelden en az bir cevabı kendisi puanlar; sonuçlar farklı çıkarsa birlikte bakılır.
