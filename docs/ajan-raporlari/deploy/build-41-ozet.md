# AI Test Ajanı Raporu, 6c: build özeti

- Build: ydg-itops-manager #41
- Sonuç: **FAILURE**
- Commit: e034b1e6a7
- Rapor tarihi: 29.12.2026 17:24

## Kesin bilgi

Jenkins'in build kaydından Python ile çıkarıldı; model kullanılmadı.

| Aşama | Durum |
|---|---|
| Checkout | GEÇTİ |
| Build | GEÇTİ |
| Unit Test | GEÇTİ |
| Run | GEÇTİ |
| Integration Test | GEÇTİ |
| E2E Test | GEÇTİ |
| AI Agent Test | GEÇTİ |
| Deploy | KALDI |

```text
Kalan aşama: Deploy
Geçen aşamalar: Checkout, Build, Unit Test, Run, Integration Test, E2E Test, AI Agent Test
Testler: 43 test, 0 kaldı, 0 atlandı
Deploy aşamasında hatadan önceki son komut: + docker/canli/deploy.sh
Günlük: Container ydg-canli-api-1 Error dependency api failed to start
Günlük: dependency failed to start: container ydg-canli-api-1 is unhealthy
Günlük: ERROR: build-41-e034b1e canlıda doğrulanamadı. API günlüğündeki hatalar:
Günlük: org.springframework.dao.EmptyResultDataAccessException: Incorrect result size: expected 1, actual 0
6a: sorun yok (çıkış kodu 0).
6b: 17/17 senaryo çalıştı: 14 uyumlu, 3 insan kontrolü bekliyor, 0 sunucu hatası; 1 senaryo geçersiz. Çıkış kodu 0.
Konteynerler: browser Up About a minute (healthy); web Up 4 minutes; api Up 4 minutes (healthy); db Up 4 minutes (healthy)
API günlüğünde ERROR satırı yok.
```

## AI yorumu, doğrulanmadı

> Model `qwen3:4b-instruct` yalnızca yukarıdaki özeti gördü. Yorum yanlış olabilir ve build sonucunu etkilemez.

- **Olası neden:** API servisi başlatıldığında veritabanından beklenen bir kaydı bulamıyor. Bu, veritabanında veri eksikliği veya başlatma sırasında veritabanı bağlantısında bir hata olabilir. Spring'in 'EmptyResultDataAccessException' hatası, sorgu sonucunda beklenen bir kayıt bulunmadığını gösterir ve bu, veritabanı başlatma aşamasında bir sorun olabilir.
- **İlk bakılacak yer:** api konteynerinin başlatıldığında 'dependency failed to start' hatası oluştuğu için, ydg-canli-api-1 konteynerinin başlatma sürecindeki API servisini çalıştıran Spring uygulamasının giriş noktası (örneğin, bir veritabanı bağlantısı veya bir kaynak ID'yi bulma işlemi) olmalı. Bu nedenle, API'nin başlangıç sırasında çalıştırılan SQL sorgusunun doğru şekilde çalışıp çalışmadığını kontrol etmek gerekir.

- 29 sn, prompt 478 token, cevap 240 token
- Model bellekten çıkarıldı (/api/ps ile doğrulandı).
