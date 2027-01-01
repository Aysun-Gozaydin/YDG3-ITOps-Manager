# ITOps Manager: CI/CD ve Yapay Zekâ Destekli Test Otomasyonu

Yazılım Doğrulama ve Geçerleme (YDG) dersinin final projesi.

**Uygulama:** Kurumun cihazlarını, zimmetlerini, destek taleplerini ve bakım kayıtlarını yöneten web uygulaması. Üç rol vardır: Admin, BT personeli, çalışan.

**Projenin amacı:** Her push'ta uygulamayı otomatik derlemek, üç seviyede test etmek, AI ajanıyla test eksiklerini aramak ve yalnızca testten geçen sürümü canlı ortama kurmak.

Teknolojiler: Java 25, Spring Boot 3.5.6, PostgreSQL 16, React, JUnit 5, Mockito (yalnızca stub), Selenium, JaCoCo, Jenkins, Docker Compose, Python 3, Ollama.

## CI/CD hattı

```text
GitHub push
    ↓  (webhook ile hemen; tünel kapalıysa Jenkins 5 dakikada bir GitHub'a bakar)
1 Checkout → 2 Build → 3 Unit Test → 4 Run → 5 Integration Test → 6 E2E Test → 7 AI Agent Test → 8 Deploy
```

| Aşama | Ne yapar? |
|---|---|
| Run | Veritabanı, API, web ve test tarayıcısını docker compose ile sıfırdan açar |
| AI Agent Test | Testi eksik kodu bulur, sonra gereksinimlerden senaryo üretip API'de dener |
| Deploy | Testlerden geçen imajı canlı ortama kurar ve doğrular; doğrulama kalırsa önceki sürüme döner |

Bir aşama kalırsa sonrakiler çalışmaz, sürüm canlıya çıkmaz. Hattın tanımı: [Jenkinsfile](Jenkinsfile).

Webhook tüneli yalnızca sunumda açılır: `ngrok/tunel.sh ac`, `ngrok/tunel.sh kapat`. Dışarıya yalnızca `/github-webhook/` yolu açılır; Jenkins gelen isteğin imzasını doğrular.

## Docker ile çalıştırma

Gereken: Docker Desktop. Gizli değerler `.env` dosyasındadır ve git'e girmez.

```bash
cp .env.example .env                  # değerleri doldurun
docker compose up -d --build --wait   # test ortamını açar
docker compose down                   # kapatır (-v eklenirse test veritabanı da silinir)
```

| Ortam | Adres |
|---|---|
| Test: web | http://localhost:15173 |
| Test: API sağlık adresi | http://localhost:18080/api/health |
| Test: tarayıcıyı canlı izleme | http://localhost:17900/?autoconnect=1&resize=scale |
| Canlı: web | http://localhost:25173 |
| Jenkins | http://localhost:8081 |

Test ortamında hazır üç hesap vardır: `serkan.aydemir` (Admin), `derya.kocak` (BT), `emre.yalcin` (çalışan), hepsi `@itops.local`. Parolaları `.env`'deki `E2E_PASSWORD` değeridir.

Test ortamı her build'de sıfırlanır. Canlı ortamın veritabanı kalıcıdır ve onu yalnızca Jenkins'in Deploy aşaması günceller.

## Testler: 44 test

| Seviye | Dosya | Test | Neyi sınar? |
|---|---|---|---|
| Birim | 4 (`*Test`) | 25 | Parola, garanti tarihi, giriş kilidi, pasif hesap ve departman kuralları; veritabanı yok |
| Entegrasyon | 5 (`*ApiTest`) | 15 | Giriş, zimmet, talep ve yetki; API + gerçek PostgreSQL |
| E2E | 3 (`*E2ETest`) | 4 | Selenium ile giriş, zimmet ve talep akışları |

Gereken: Java 25 ve Maven. Entegrasyon ve E2E için test ortamı açık olmalıdır.

```bash
set -a; . ./.env; set +a     # parolaları ekrana yazmadan ortama alır
cd backend

mvn -B clean test            # birim

DB_PASSWORD="$POSTGRES_PASSWORD" \
TEST_DB_URL=jdbc:postgresql://localhost:15432/iots_manager_test \
mvn -B clean verify          # birim + entegrasyon + kapsam raporu

mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify   # E2E
```

E2E'yi yavaş izlemek için son komutun başına `E2E_SLOW_MS=800` yazılır.

E2E varsayılan olarak Docker'daki Chromium'da çalışır (Jenkins de bunu kullanır). Bu bilgisayardaki gerçek Chrome'da, görünür pencereyle izlemek için proje klasöründe:

```bash
(set -a; . ./.env; set +a; E2E_BROWSER=local E2E_SLOW_MS=800 mvn -B -f backend/pom.xml -Pe2e test-compile failsafe:integration-test failsafe:verify)
```

Chrome her testte boş, geçici bir profille açılır; kişisel profil kullanılmaz. Test sürerken klavyeye ve fareye dokunmayın: yazılanlar test penceresine gidebilir.

## AI test ajanı

Python ile yazıldı, ek paket istemez. Model Ollama'da yerel çalışır: `qwen3:4b-instruct`.

| Parça | Ne yapar? | Hattı durdurur mu? | Sınırı |
|---|---|---|---|
| 6a [agent.py](ai-agent/agent.py) | Silinen testi, testsiz yeni service metodunu, kritik metotlarda düşen kapsamı bulur | Evet; kararı kurallar verir, model yalnızca öneri yazar | Testin doğru şeyi kontrol ettiğini ölçmez; yalnızca `service` paketindeki yeni `public` metotlara bakar |
| 6b [scenarios.py](ai-agent/scenarios.py) | Gereksinimden senaryo üretir, çalışan API'de dener | Yalnızca API 5xx verirse veya ajan çalışamazsa | Model yanlış sonuç bekleyebilir; farkları insan inceler. 63 durumdan 17'si deneniyor |
| 6c [build_report.py](ai-agent/build_report.py) | Build kaydını özetler, kırmızı build'de olası nedeni yazar | Hayır | Kaynak kodu görmez; olası neden yanlış çıkabilir |

Raporlar her build'e eklenir: `ai-agent-rapor.md`, `ai-agent-senaryolar.md`, `ai-agent-ozet.md`.

## Veritabanı

PostgreSQL şeması [database/](database) altındadır: 22 tablo, 9 view, 6 fonksiyon ve trigger'lar. Docker ilk kurulumda bunları kendisi yükler. Tasarım: [VERITABANI_TASARIMI.md](docs/VERITABANI_TASARIMI.md), [ER_DIYAGRAMI.md](docs/ER_DIYAGRAMI.md).

## Belgeler

- [YDG_SUNUM.md](docs/YDG_SUNUM.md): sunum akışı, hazır denemeler, olası sorular
- [YDG_KONTROL_LISTESI.md](docs/YDG_KONTROL_LISTESI.md): duyurudaki maddeler ve kanıtları, test tasarımları
- [AI_AJANI_KARARLARI.md](docs/AI_AJANI_KARARLARI.md): ajanın kararları, sınırları ve denemeleri; örnek raporlar [ajan-raporlari/](docs/ajan-raporlari)
- [CI_CD_DENETIMI.md](docs/CI_CD_DENETIMI.md): sunum öncesi denetim, bulgular ve ölçümler
- [DEPLOY_KARARLARI.md](docs/DEPLOY_KARARLARI.md): canlı ortam, doğrulama ve geri dönüş
- [PROMPT_GUNLUGU.md](docs/PROMPT_GUNLUGU.md): yapay zekâya verilen önemli prompt'lar
- [ekran_goruntuleri/final/](docs/ekran_goruntuleri/final): arayüzün son ekran görüntüleri
- [KOD_REHBERI.md](docs/KOD_REHBERI.md), [BACKEND_MODULLERI.md](docs/BACKEND_MODULLERI.md): uygulama kodu ve API
