# AI Test Ajanı Raporu, 6c: build özeti

- Build: ydg-itops-manager #39
- Sonuç: **FAILURE**
- Commit: 452a25a125
- Rapor tarihi: 29.12.2026 17:14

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
| AI Agent Test | KALDI |
| Deploy | ATLANDI |

```text
Kalan aşama: AI Agent Test
Geçen aşamalar: Checkout, Build, Unit Test, Run, Integration Test, E2E Test
Atlanan aşamalar: Deploy
Testler: 42 test, 0 kaldı, 0 atlandı
AI Agent Test aşamasında hatadan önceki son komut: + python3 ai-agent/agent.py --base 49a2826947b12c9ec98d87c7b28d8530623544e0
Günlük: [KALDI] Kural 1: Test artık çalışmıyor (silinmiş): LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords
6a: 1 sorun, aşama başarısız (çıkış kodu 1).
6a Kural 1 KALDI: Test artık çalışmıyor (silinmiş): LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords
6b: bu build'de rapor yok (çalışmadı veya yarıda kaldı).
Konteynerler: browser Up 1 second (health: starting); web Up 2 minutes; api Up 2 minutes (healthy); db Up 2 minutes (healthy)
API günlüğünde ERROR satırı yok.
```

## AI yorumu, doğrulanmadı

> Model `qwen3:4b-instruct` yalnızca yukarıdaki özeti gördü. Yorum yanlış olabilir ve build sonucunu etkilemez.

- **Olası neden:** LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords testinin silinmesi, testin artık çalışmadığını gösterir ve bu, AI Agent Test aşamasında beklenen davranışın bozulmasına neden olabilir. AI Agent, bu testi doğrudan etkileyecek bir yapıya sahip olabilir, bu yüzden testin silinmesi, hata oluşmasına neden olabilir. Hata, AI Agent'in bir yapılandırma veya davranış değişikliğiyle doğrudan ilişkili olabilir.
- **İlk bakılacak yer:** ai-agent/agent.py dosyasının çalıştırılmasından sonra LoginLockTest.g1_shouldStayOpenAfterFourWrongPasswords testinin silinmiş olmasından kaynaklanan hata, AI Agent Test aşamasında doğrudan etkili olabilir. Geliştirici, bu testin silinmesiyle ilgili bir kaynak dosya veya yapılandırma değişikliğinin yapıldığı yerde kontrol etmeli.

- 36 sn, prompt 469 token, cevap 236 token
- Model bellekten çıkarıldı (/api/ps ile doğrulandı).
