# YDG Final Projesi: Gereksinim Kontrol Listesi ve Yol Haritası

Kaynak: hocanın "CI/CD ve Yapay Zekâ Destekli Yazılım Test Otomasyonu" duyurusu.
Bir madde yalnızca çalıştığı görüldükten sonra işaretlenir.

Hedef akış: `GitHub push → Jenkins → Checkout → Build → Unit Test → Run (docker compose) → Integration Test → E2E Test → AI Agent Test → Deploy`

## Gereksinimler

| Aşama | Hocanın beklentisi | Durum | Karşılığı |
|---|---|---|---|
| Code Commit | Kod Git ile yönetilir | Var | GitHub deposu |
| Code Commit | Push, pipeline'ı otomatik tetikler | Yok | Adım 4 |
| Unit Test | JUnit ile sınıf ve metot testleri | Kısmen | `service/`, `security/`, `exception/` testleri; ders konularına göre düzenleme Adım 2 |
| Unit Test | Sonuçlar raporlanır | Kısmen | Surefire raporu yerelde oluşur; pipeline'da yayımlama Adım 4 |
| Integration Test | Katman, veritabanı ve API etkileşimi | Kısmen | `integration/` testleri; ders konularına göre gözden geçirme Adım 3 |
| E2E Test | Selenium ile kullanıcı senaryoları | Yok | Adım 5 |
| AI Agent Test | Senaryo üretme, çalıştırma, log inceleme, rapor | Yok | Adım 6 |
| Deploy | Otomatik paketleme, dağıtım ve doğrulama | Yok | Adım 7 |
| Genel | Hata olursa sonraki aşamaya geçilmez | Yok | Adım 4'te kurulur, her aşamada denenir |

## Test seçme kuralları

- Testler derste işlenen konulara dayanır; her test dosyası **tek bir konuyu** gösterir.
- Her test kısa tutulur: hazırlık, işlem, kontrol. Beklenen sonuç koddan değil gereksinimden gelir.
- Derste, proje duyurusunda veya hocanın tahtasında geçmeyen ek test aracı kullanılmaz.
- Aynı şeyi ikinci kez deneyen test yazılmaz.

## Test planı

### Birim testleri (veritabanı yok)

| Dosya | Sınanan kural | Ders konusu | Durum |
|---|---|---|---|
| `PasswordPolicyTest` | Parola uzunluğu | Hafta 2: sınır değer analizi | Tamamlandı |
| `AssetWarrantyTest` | Garanti tarihleri birlikte girilir, bitiş başlangıçtan önce olamaz | Hafta 3: karar tablosu; Hafta 6: dalların tabloyla izlenmesi | Tamamlandı |
| `LoginLockTest` | 5 hatalı girişte hesap 15 dakika kilitlenir | Hafta 4: durum geçişi; Hafta 5: sabit saat | Tamamlandı |
| `DepartmentStatusTest` | Aktif çalışanı olan departman pasife alınamaz | Hafta 5: stub | Tamamlandı |

### Entegrasyon testleri (API + gerçek PostgreSQL), Hafta 7

| Dosya | Sınanan akış | Durum |
|---|---|---|
| `LoginApiTest` | Doğru parola 200 ve token, yanlış parola 401 ve token yok | Tamamlandı |
| `AssignmentApiTest` | Zimmetlenen cihaz `ASSIGNED` olur ve zimmet doğru çalışana yazılır; zimmetli cihaza ikinci zimmet 409 alır ve mesaj "yalnızca AVAILABLE" içerir (trigger reddeder, transaction iptal olduğu için sonrasında sorgu yapılmaz) | Tamamlandı |
| `TicketApiTest` | Açıklamasız kapatma 400 alır ve talep durumu değişmez (DB'den kontrol); açıklamalı kapatma 200 ve `CLOSED` | Tamamlandı |

### E2E testleri (Selenium ile tarayıcı), Hafta 8

| Dosya | Kullanıcı senaryosu | Durum |
|---|---|---|
| `LoginE2ETest` | Kullanıcı giriş yapar; yanlış parolada hata mesajı görür | Adım 5 |
| `TicketE2ETest` | Çalışan talep açar ve listede görür | Adım 5 |
| `AssignmentE2ETest` | BT personeli cihaz zimmetler, cihaz zimmetli görünür | Adım 5 |

## AI test ajanı

Ollama'da çalışan küçük bir ajan, test yazılmamış kodu bulur.

1. JaCoCo raporundan ve git farkından testi olmayan metotları çıkarır.
2. Bu metotları modele verir; model riski açıklar ve test senaryosu önerir.
3. Testi olmayan kritik veya yeni bir metot varsa aşama başarısız olur ve rapor yazılır.

Başarısızlık kararını kapsam verisi verir, modelin yorumu vermez; böylece aynı durumda sonuç hep aynı çıkar.
Sunumda denenecek iki durum: bir testi silmek ve testsiz yeni bir metot eklemek.

## Yol haritası (22 Aralık - 5 Ocak)

| Adım | İş | Hedef tarih | Durum |
|---|---|---|---|
| 1 | Birim ve entegrasyon testlerini ayrı komutlara ayırma, `PasswordPolicyTest` | 22 Aralık | Tamamlandı |
| 2 | Kalan 3 birim testi | 23-24 Aralık | Tamamlandı |
| 3 | 3 entegrasyon testi | 25-26 Aralık | Tamamlandı |
| 4a | Eski testlerin silinmesi | 26 Aralık | Tamamlandı |
| 4b | Jenkins: Checkout, Build, Unit Test; Poll SCM ile tetikleme | 27 Aralık | Tamamlandı |
| 4c | docker compose ile DB + API + Web; pipeline'da Run ve Integration Test | 28-29 Aralık | |
| 5 | 3 Selenium testi ve pipeline'a eklenmesi | 30-31 Aralık | |
| 6 | AI test ajanı ve raporu | 1-2 Ocak | |
| 7 | Deploy, sağlık kontrolü, ngrok ile webhook | 3 Ocak | |
| 8 | README, sunum notları, sunum provası | 4-5 Ocak | |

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
