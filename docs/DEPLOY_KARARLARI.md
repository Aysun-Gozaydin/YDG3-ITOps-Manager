# Deploy: Kararlar ve Kanıt

Adım 7 (29.12.2026). Kararlar Aysun'a aittir. Dosyalar: `docker-compose.canli.yml`, `docker/canli/` (`deploy.sh`, `init.sh`, `ilk_yonetici.sql`), Jenkinsfile'daki "Deploy" aşaması.

## Nasıl çalışır?

1. Bütün testler geçtiyse Jenkins `docker/canli/deploy.sh`'yi çalıştırır; bir aşama kaldıysa Deploy atlanır.
2. Test konteynerlerinin çalıştırdığı API ve web imajı `build-<no>-<commit>` diye etiketlenir. Yeniden derleme yoktur.
3. Canlıda çalışan sürümün etiketi not edilir, yeni sürüm başlatılır.
4. Üç şey doğrulanır: çalışan imajın kimliği, sağlık adresi (`/api/health`), web sayfası. Son ikisi kullanıcının adresinden, web üzerinden denenir.
5. Biri kalırsa API günlüğündeki hata konsola yazılır, önceki sürüm başlatılıp doğrulanır, aşama yine kırmızı olur.

## Kararlar

| Karar | Ne seçtik | Neden | Elenen seçenek | Sınırı |
|---|---|---|---|---|
| Ortam | Ayrı compose projesi `ydg-canli`, yalnızca web açık (`127.0.0.1:25173`) | Test ortamı her build'de sıfırlanır; canlı bundan etkilenmemeli | Tek ortam; canlıyı test compose dosyasına eklemek | İki ortam da aynı bilgisayarda. |
| Kalıcı veri | `external` volume `ydg-canli_db-data` | Compose `external` volume'u `down -v` ile bile silmez | Normal volume | Elle `docker volume rm` yine siler. |
| İmaj | Test konteynerinin imajı etiketlenir | Test edilen ile dağıtılan aynı olsun | Deploy'da yeniden derlemek | Eski etiketler kendiliğinden silinmez. |
| Sürüm kanıtı | İmaj kimliği (sha256) karşılaştırması | Uygulama kodu değişmez, aynılığı doğrudan gösterir | `/api/health`'e sürüm alanı | Sürüm tarayıcıda görünmez. |
| Geri dönüş | Doğrulama kalırsa önceki etiket yeniden başlatılır | Eski imaj zaten hazır | Elle müdahale | Veritabanını geri almaz. İlk dağıtımda dönülecek sürüm yoktur. |
| İlk yönetici | `admin@itops.local`, yalnızca veritabanı ilk kurulurken; geçici parola Jenkins Credentials'tan, ilk girişte değiştirilir | Test ortamının örnek verisi ve test hesapları canlıya girmesin | Elle komut | Credential sonradan değişirse hesabın parolası değişmez. |
| Gizli değerler | Canlı için ayrı üç credential | Test ortamının token'ı veya parolası canlıda geçmesin | Ortak değerler | – |
| Bellek | API'ye `-Xmx256m`, canlı hep açık | 8 GB'ta test ortamı ve modelle birlikte çalışıyor | Test ortamını durdurmak | API konteyneri toplamda yaklaşık 420 MB kullanır (Java belleği dışında kalan kısım dahil). |

**Diğer sınırlar:** Şema değişikliği canlıya kendiliğinden uygulanmaz. Sağlam dağıtımda birkaç saniye, bozuk sürümde geri dönüş bitene kadar yaklaşık 1,5 dakika kesinti olur: eski sürüm, yenisi başlarken kapalıdır.

## Başlangıç verisi (01.01.2027)

Aysun'un kararıyla canlıya küçük bir kurum verisi eklendi: `docker/canli/baslangic_verisi.sql`. 3 departman, 10 çalışan, 15 cihaz, 8 zimmet, 6 talep, 4 bakım, 1 arıza kaydı. Dosyayı Jenkins çalıştırmaz; bir kez elle yüklendi, ikinci kez çalıştırılırsa kendisi durur.

- **Hesap açılmadı.** Yükleme öncesi ve sonrası `users` tablosunun özeti aynı: yönetici hesabı ve parolası değişmedi.
- **Talepler ve bakımlar atanmamış.** Atanan kişi aktif bir BT hesabı olmalıdır, canlıda yalnızca yönetici hesabı var. Bu yüzden "İşlemde" veya "Çözüldü" talep de yok: 4 açık, 2 kapalı.
- **Denetim kaydı eklenmedi.** O tablo yalnızca gerçek kullanıcı işlemlerini gösterir.
- Yükleme ve geri alma önce canlının geçici bir kopyasında denendi.

**Geri alma:** yedeğin tamamı geri yüklenir, çünkü kayıtlar tek tek silinemez (trigger engeller). Yedekten sonra canlıda yapılan her şey, parola değişikliği dahil, kaybolur. Yedek depoda değildir: `~/ydg-canli-yedek/canli-20270101-2153.dump`.

```bash
docker exec -i ydg-canli-db-1 pg_restore -U postgres -d iots_manager --clean --if-exists --single-transaction --exit-on-error < ~/ydg-canli-yedek/canli-20270101-2153.dump
```

## Kanıt: Jenkins

| Build | Değişiklik | Sonuç |
|---|---|---|
| #37 | Deploy aşaması eklendi | Yeşil. İlk dağıtım: `build-37-bcd72c2` |
| #38 | Belgeler | Yeşil. `build-38-49a2826`; önceki build'den sonra eklenen kayıt duruyor |
| #39 | `LoginLockTest.g1` silindi | **Kırmızı (beklenen).** AI Agent Test Kural 1 ile kaldı, Deploy atlandı. Canlı konteynerin kimliği ve başlama saati değişmedi |
| #40 | #39'un `git revert`'i | Yeşil. `build-40-edd1473` |
| #41 | Sağlık kontrolü örnek veriye (`Muhasebe` departmanı) bağlandı | **Kırmızı (beklenen).** 43 test geçti, Deploy kaldı, `build-40-edd1473`'e dönüldü ve doğrulandı |
| #42 | #41'in `git revert`'i | Yeşil. `build-42-d5b6223`; canlı sağlam sürümde |

**#41 neyi gösteriyor?** Testler örnek veriyle çalışır; o gün canlıda örnek veri yoktu. (Başlangıç verisiyle canlıda artık `Muhasebe` var, aynı deneme bugün kalmaz.) Bu hatayı hiçbir test görmedi, yalnızca dağıtım sonrası doğrulama yakaladı.

**İmaj kimliği (#38):** test ve canlı konteynerleri aynı imajı çalıştırıyordu. API `sha256:2ea2de777d7e…`, web `sha256:6666da330e2b…`.

**Kalıcı veri:** #37'den sonra canlıya `İnsan Kaynakları` departmanı eklendi (SQL ile, 14:06:30 UTC). #38-#42 boyunca kaldı; bu sürede her build'in Run aşaması test ortamında `docker compose down -v` çalıştırdı. PostgreSQL küme kimliği (`system_identifier`) da aynı: `7724727020604506146`.

**Test ortamı canlıya geçemiyor:** test ortamında alınan token test API'sinde 200, canlıda 401 aldı. `e2e.admin`, `e2e.bt` ve `e2e.calisan` ile canlıya giriş 401.

6c'nin #39 ve #41 için ürettiği raporlar: `docs/ajan-raporlari/deploy/`. Bunlar asıl hattın ilk kırmızı 6c raporlarıdır. 6c raporu Deploy'un kaldığını ve nedenini yazar, geri dönüldüğünü yazmaz; o bilgi konsoldadır.

## Kanıt: yerel denemeler

`deploy.sh` önce ayrı bir projeyle (`ydg-deneme`, rastgele parolalar) denendi; ortam sonra silindi.

| Durum | Sonuç | Çıkış kodu |
|---|---|---|
| İlk dağıtım bozuk | Önceki sürüm yok; API ve web kaldırıldı, veritabanı duruyor | 1 |
| Sağlam sürüm | Kuruldu, 7 sn | 0 |
| Bozuk sürüm | Önceki sürüme dönüldü, 94 sn | 1 |
| Yeniden sağlam sürüm | Kuruldu, eklenen kayıt duruyor | 0 |
| Kısa yönetici parolası | Hiçbir şeye dokunmadan durdu | 1 |
| Canlı projede `down -v` | Volume silinmedi | – |
