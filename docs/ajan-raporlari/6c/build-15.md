# AI Test Ajanı Raporu, 6c: build özeti

- Build: ydg-itops-manager #15
- Sonuç: **FAILURE**
- Commit: 24228213d6
- Rapor tarihi: 29.12.2026 15:43

## Kesin bilgi

Jenkins'in build kaydından Python ile çıkarıldı; model kullanılmadı.

| Aşama | Durum |
|---|---|
| Checkout | GEÇTİ |
| Build | GEÇTİ |
| Unit Test | GEÇTİ |
| Run | KALDI |
| Integration Test | ATLANDI |
| E2E Test | ATLANDI |

```text
Kalan aşama: Run
Geçen aşamalar: Checkout, Build, Unit Test
Atlanan aşamalar: Integration Test, E2E Test
Testler: 24 test, 0 kaldı, 0 atlandı
Run aşamasında hatadan önceki son komut: + docker compose down -v
Günlük: failed to connect to the docker API at unix:///Users/aysungozaydin/.docker/run/docker.sock; check if the path is correct and if the daemon is running: dial unix /Users/aysungozaydin/.docker/run/docker.sock: connect: no such file or directory
6a: bu build'de rapor yok (çalışmadı veya yarıda kaldı).
6b: bu build'de rapor yok (çalışmadı veya yarıda kaldı).
```

## AI yorumu, doğrulanmadı

> Model `qwen3:4b-instruct` yalnızca yukarıdaki özeti gördü. Yorum yanlış olabilir ve build sonucunu etkilemez.

- **Olası neden:** Docker daemon çalışmıyor olabilir çünkü Docker socket dosyası bulunamıyor. Bu, kullanıcıya .docker klasörünün doğru şekilde kurulmadığı ya da Docker'in başlatılmadığından kaynaklanabilir. Docker'in çalıştığı ve doğru yolun belirlendiği doğrulandıktan sonra sorun çözülebilir.
- **İlk bakılacak yer:** Docker daemon'in çalışıp çalışmadığını ve .docker/run/docker.sock dosyasının varlığını kontrol etmek için .docker klasörünün varlığını ve doğru yolunu doğrulamak gerekir. Özellikle /Users/aysungozaydin/.docker/run/docker.sock yolunun mevcut olup olmadığını kontrol etmek önemlidir.

- 9 sn, prompt 364 token, cevap 180 token
- Model bellekten çıkarıldı (/api/ps ile doğrulandı).
