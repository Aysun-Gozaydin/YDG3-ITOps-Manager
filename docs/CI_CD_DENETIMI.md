# CI/CD ve Test Denetimi (01.01.2027)

Amaç: canlı sunumdan önce hattı belgelere güvenmeden denemek. Kod değiştirmeden yapılan denemeler #52-#56, düzeltmelerden sonrakiler #57 ve sonrasıdır.

## Bulgular

| Önem | Bulgu | Kanıt | Çözüm | Durum |
|---|---|---|---|---|
| **Orta** | Jenkins bir Claude Code oturumunun alt süreciydi; oturum kapanınca kapanabilirdi | `ps`: üst süreç `claude` | `nohup` ile açma. Terminal kapatılarak denendi, Jenkins çalışmaya devam etti (üst süreç 1) | Düzeltildi |
| **Orta** | Altı aşamada süre sınırı yoktu; takılan bir aşama hattı süresiz bekletirdi | `Jenkinsfile`: yalnızca AI Agent Test ve Deploy'da `timeout` vardı | Checkout 5; Build, Unit, Integration, E2E 10; Run 20 dk. #26-#51'de en uzun süre 80 sn (Run) | Düzeltildi |
| **Orta** | Kural 2, `@Transactional public ...` biçiminde tek satıra yazılan testsiz metodu görmüyordu; hat yeşil kalırdı | Geçici klonda ajan 0 ile çıktı | Desen düzeltildi; aynı deneme artık 1 ile çıkıyor. 23 service dosyasındaki 94 metotta eski ve yeni desen aynı sonucu veriyor | Düzeltildi (Aysun'un kararı) |
| **Orta** | Üç deneme işi açıktı ve dakikada bir GitHub'a bakıyordu; biri başlarsa ana hattın konteynerlerini bozardı | `config.xml`: `* * * * *` | Jenkins'te devre dışı bırakıldı; kayıtları duruyor | Düzeltildi (Aysun'un kararı) |
| **Orta** | 8 GB bellek dar: model çalışırken takas alanı 5,1 GB'a çıktı | `sysctl vm.swapusage`, #52 sırasında | Sunum belgesine hangi uygulamaların kapatılacağı yazıldı | Belgelendi |
| Küçük | `caffeinate`, kapak kapanınca uykuyu önlemez | macOS davranışı, denenmedi | Sunum belgesine "kapak açık, şarj takılı" yazıldı | Belgelendi |
| Küçük | Run süre sınırıyla durdurulursa konteyner günlüğü yazılmazdı | `post { failure }` durdurulan aşamada çalışmaz | `unsuccessful` yapıldı | Düzeltildi |
| Küçük | Kural 2 `public` olmayan metodu ve var olan adla eklenen metodu görmez | Geçici klon | Sunum belgesine yazıldı | Bilinen sınır |
| Küçük | `@ValueSource` listesinden sınır değerleri silinince ajan uyarmıyor; assert silinince yalnızca uyarıyor | Geçici klon | Sunum belgesine yazıldı | Bilinen sınır |
| Küçük | Ollama kapalıysa 6b senaryo çalıştırmaz ama aşama yeşil kalır | `scenarios.py`; karar böyle | Yeşil build'de raporun ilk satırına bakılmalı | Bilinen sınır |
| Küçük | 6b hiçbir build'de BT rolünü denemedi: 63 birleşimden 17'si | #56 raporu | – | Bilinen sınır |
| Küçük | Pasif hesabın giremediğini sınayan otomatik test yok | 43 test okundu | `LoginLockTest` G6 eklendi; klonda pasif hesap kontrolü kaldırılınca 25 birim testinden yalnızca o kaldı | Düzeltildi (Aysun'un kararı, #60) |
| Küçük | Her build iki imaj etiketi bırakıyor; 21 sürüm birikmişti | `docker images` | #55 ve öncesinin 36 etiketi silindi; #56, #57, #58 duruyor (canlı #58). Yalnızca 0,2 GB açıldı: disk için acil değilmiş | Düzeltildi (Aysun'un kararı) |
| Küçük | `ydg-deneme-a` #1 günlüğünde bir test JWT'si var | Parola taraması | Anahtarı her test çalışmasında rastgele üretiliyor, token hiçbir ortamda geçmez | Zararsız |

Kritik bulgu yok.

## Soğuk açılış

Docker, Ollama, Jenkins ve tünel kapatıldı; `YDG_SUNUM.md` adımları sırayla uygulandı.

| Adım | Başlangıçtan itibaren |
|---|---|
| Docker cevap verdi | 5 sn |
| Ollama ve model hazır | 7 sn |
| Test ortamı sağlıklı, 15173 açıldı | 19 sn |
| Jenkins ve canlı site açıldı | 25 sn |

Mac yeniden başlatılmadı; yeniden başlatmadan sonra süre daha uzun olabilir.

## Kararlılık (süreler saniye)

| Build | Başlatan | Sonuç | Toplam | Checkout | Build | Unit | Run | Integration | E2E | AI Agent | Deploy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| #52 | Elle | Yeşil | 182 | 1 | 5 | 4 | 18 | 13 | 17 | 113 | 8 |
| #53 | Elle | Yeşil | 171 | 1 | 4 | 4 | 18 | 13 | 15 | 106 | 8 |
| #54 | Elle | Yeşil | 172 | 1 | 4 | 4 | 18 | 13 | 16 | 106 | 8 |
| #55 | Elle | Yeşil | 172 | 1 | 4 | 4 | 18 | 12 | 15 | 107 | 8 |
| #56 | Elle | Yeşil | 169 | 1 | 4 | 4 | 18 | 13 | 15 | 104 | 8 |
| #57 | Webhook | Yeşil | 174 | 2 | 4 | 4 | 18 | 13 | 15 | 106 | 8 |
| #58 | Poll SCM | Yeşil | 170 | 1 | 4 | 4 | 18 | 13 | 16 | 103 | 8 |

Yedi build'in 6b sonucu da aynı: 17/17 senaryo çalıştı, 14 uyumlu, 3 insan kontrolü, 0 sunucu hatası.

## Gerçek Chrome (`E2E_BROWSER=local`)

| Mod | Sonuç | Süreler |
|---|---|---|
| Hızlı, 3 tur | 3/3, her turda 4 test | 21, 16, 15 sn |
| Yavaş (800 ms), 3 tur | 3/3, her turda 4 test | 95, 98, 98 sn |

**Önceki hatanın nedeni klavye girişiydi.** Ekran görüntüsündeki metin `e2 e.dcea lieskanle @itops.local`, beklenen `e2e.calisan@itops.local`. Beklenen harflerin hepsi sırasıyla yerinde; kalan 9 karakter için tek olasılık ` de ekle `. `d`, `k` ve boşluk beklenen adreste hiç yok: zamanlama hatası harf kaybettirebilir, ama yeni harf üretemez. Bu altı turda Mac'in girdi sayacı (`HIDIdleTime`) hiç sıfırlanmadı, yani dokunulmadı; hata da çıkmadı.

## Tetikleme

| Deneme | Sonuç |
|---|---|
| Tünel açık, iki commit'li tek push | #57 12 sn sonra başladı: `Started by GitHub push`. 21:18'deki yoklama `already built by 57 / No changes` yazdı; tek build |
| Tünel kapalı push | GitHub'ın webhook isteği 404 aldı; #58 push'tan yaklaşık 5 dk sonra (21:18:06 → 21:23) başladı: `Started by an SCM change` |
| Tünelden 9 yol, GET ve POST | `/github-webhook/` dışındakiler 404. Aynı yolun `%67ithub-webhook/` yazımı POST'ta Jenkins'e ulaşıyor ve 403 alıyor |
| İmzasız push | 400 |

## Hata kapıları (Jenkins kayıtlarından)

| Kalan aşama | Build | Atlananlar |
|---|---|---|
| Unit Test | `ydg-hata-denemesi` #1 | Run, Integration Test (o zamanki hattın tamamı) |
| Integration Test | `ydg-deneme-a` #1 | E2E, AI Agent Test, Deploy |
| E2E Test | #24 | AI Agent Test (o zaman Deploy yoktu) |
| AI Agent Test, 6a | #39 | Deploy |
| AI Agent Test, 6b | `ydg-deneme-b` #1 | Deploy |
| Deploy | #41 | Son aşama; `build-40-edd1473` sürümüne dönüldü |

## Jenkinsfile

- Temiz başlangıç: `mvn clean` eski raporları, `docker compose down -v` test veritabanını siler.
- Üç test aşaması da raporunu `post { always }` ile yayımlar.
- Hatayı yutan üç yer var, üçü de test sonucunu etkilemez: tarayıcı konteynerini durdurma, yeniden başlatma ve 6c raporu (`catchError`).
- Süre sınırının gerçekten dolduğu bir build denenmedi; Jenkinsfile, Jenkins'in denetleyicisinden geçti.

## Testlerin kalitesi

Geçici klonda uygulama kuralları dört grup hâlinde bilerek bozuldu, birim ve entegrasyon testleri çalıştırıldı.

- 39 çalıştırmanın 36'sı en az bir bozuk kuralda kaldı. Kalan üçü `PasswordPolicyTest`'in 0, 9 ve 71 uzunluğundaki değerleri; asıl sınırları komşu değerler (7, 8, 72, 73) yakalıyor.
- Birbirine bağlı test bulunmadı: entegrasyon testleri `@Transactional`, birim testleri her testte yeni nesne kurar, E2E her testte yeni tarayıcı açar. Zimmet ve talep E2E testleri benzersiz etiket kullanır.
- E2E testleri bu denemeye girmedi, yalnızca okunarak incelendi.
- Beklentiler `CLAUDE.md` bölüm 3'teki gereksinimlerle uyuşuyor. Tek istisna varsayılan `MEDIUM` önceliği: kaynağı veritabanı tasarımı, testte de yazılı.

## Güvenlik

- Git geçmişindeki 520 dosya sürümü, commit mesajları, Jenkins günlükleri ve raporları tarandı. `.env` içindeki üç değerden hiçbiri geçmiyor. Canlı ortamın parolaları okunmadı; onlar için yalnızca genel parola ve token kalıpları arandı.
- Jenkins, test ortamı, canlı web ve Ollama yalnızca `127.0.0.1`'e açık; Mac'in ağ adresinden denenen 8081, 18080 ve 25173 cevap vermedi. Canlı API ve veritabanının açık portu yok. `5433` bütün ağa açık, ama başka bir projenin veritabanı.
- Jenkins anonim erişime ve kayda kapalı.

## Dayanıklılık

Diskte 42 GB boş, Jenkins klasörü 439 MB. Eski build kayıtları sunumda kanıt olduğu için otomatik silme eklenmedi.

## Canlı ortam

Denetimin başında, #56'dan ve #58'den sonra aynı: PostgreSQL küme kimliği `7724727020604506146`, 2 departman, 1 kullanıcı, 8 denetim kaydı. #58'den sonra canlıda `build-58-4c6ed2c` çalışıyor; imaj kimliği test konteynerlerininkiyle aynı. Yönetici girişini Aysun dener.

## Duyurudaki 26 madde

Maddelerin tam metni `YDG_KONTROL_LISTESI.md`'dedir. Aşağıdaki kayıtlar bu denetimde açılıp okundu; 26 maddenin hepsinin kanıtı var.

| Aşama | Maddeler | Sayı | Açılan kanıt |
|---|---|---|---|
| Code Commit | Git ile yönetim; commit ve push; otomatik tetikleme | 3 | 105 commit, 9 farklı gün (6 Aralık - 1 Ocak); webhook #57, Poll SCM #58 |
| Unit Test | Sınıf ve metot testleri; JUnit senaryoları; raporlama; hatada durma | 4 | 24 test (#56); `ydg-hata-denemesi` #1'de 2 test kaldı, sonrası atlandı |
| Integration Test | Katmanlar; veritabanı; API; hata tespiti | 4 | 15 test, `Database version: 16.13` (#56); `ydg-deneme-a` #1'de 403 yerine 201 |
| E2E Test | Senaryolar; arayüz; Selenium; baştan sona doğrulama | 4 | 4 test (#56) ve gerçek Chrome'da 6 tur; #24'te kalan test ve ekran görüntüsü |
| AI Agent | Senaryo üretme; eksik test bulma; çalıştırma; hata tespiti; rapor; log inceleme | 6 | #56 raporları (17/17); #27 ve #39 Kural 1; #29 Kural 2; `ydg-deneme-b` #1'de iki 500 hatası; #41 özeti |
| Deploy | Otomatik build; paketleme; ortama deploy; doğrulama | 4 | #37 ilk dağıtım, #56 imaj kimliği, #41 geri dönüş |
| Genel | Hatada sonraki aşamaya geçilmemesi | 1 | Yukarıdaki "Hata kapıları" tablosu |

Tahtadaki akış (Checkout → Build → Unit → Run → Integration → E2E → AI Agent → Deploy) #52-#58'de bu sırayla çalıştı.

Sınır: log incelemede modelin yorumu her zaman doğru değil; raporda "doğrulanmadı" başlığında duruyor.
