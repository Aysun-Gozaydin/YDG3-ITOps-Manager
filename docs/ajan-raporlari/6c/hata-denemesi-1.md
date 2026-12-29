# AI Test Ajanı Raporu, 6c: build özeti

- Build: ydg-hata-denemesi #1
- Sonuç: **FAILURE**
- Commit: 00d50238a5
- Rapor tarihi: 29.12.2026 15:43

## Kesin bilgi

Jenkins'in build kaydından Python ile çıkarıldı; model kullanılmadı.

| Aşama | Durum |
|---|---|
| Checkout | GEÇTİ |
| Build | GEÇTİ |
| Unit Test | KALDI |
| Run | ATLANDI |
| Integration Test | ATLANDI |

```text
Kalan aşama: Unit Test
Geçen aşamalar: Checkout, Build
Atlanan aşamalar: Run, Integration Test
Testler: 24 test, 2 kaldı, 0 atlandı
Kalan test: PasswordPolicyTest.shouldRejectPasswordMadeOfSpaces (Unit Test): expected: <Parola yalnızca boşluktan oluşamaz> but was: <Parola en az 8 karakter olmalıdır>
  Kod yolu: com.itops.manager.service.PasswordPolicyTest.shouldRejectPasswordMadeOfSpaces(PasswordPolicyTest.java:71)
Kalan test: PasswordPolicyTest.shouldAcceptPasswordInsideLimits(int)[1] (Unit Test): Unexpected exception thrown: com.itops.manager.exception.ApiException: Parola en az 8 karakter olmalıdır
  Kod yolu: com.itops.manager.service.PasswordPolicyTest.shouldAcceptPasswordInsideLimits(PasswordPolicyTest.java:26) <- com.itops.manager.exception.ApiException.badRequest(ApiException.java:22) <- com.itops.manager.service.PasswordPolicy.validate(PasswordPolicy.java:22)
Unit Test aşamasında hatadan önceki son komut: + mvn -B test
Günlük: [ERROR] Tests run: 10, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 0.042 s <<< FAILURE! -- in com.itops.manager.service.PasswordPolicyTest
Günlük: [ERROR] com.itops.manager.service.PasswordPolicyTest.shouldRejectPasswordMadeOfSpaces -- Time elapsed: 0.004 s <<< FAILURE!
Günlük: [ERROR] com.itops.manager.service.PasswordPolicyTest.shouldAcceptPasswordInsideLimits(int)[1] -- Time elapsed: 0.006 s <<< FAILURE!
Günlük: [ERROR] PasswordPolicyTest.shouldAcceptPasswordInsideLimits:26 Unexpected exception thrown: com.itops.manager.exception.ApiException: Parola en az 8 karakter olmalıdır
Günlük: [ERROR] PasswordPolicyTest.shouldRejectPasswordMadeOfSpaces:71 expected: <Parola yalnızca boşluktan oluşamaz> but was: <Parola en az 8 karakter olmalıdır>
Günlük: [ERROR] Tests run: 24, Failures: 2, Errors: 0, Skipped: 0
Günlük: [ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.5.4:test (default-test) on project itops-manager: There are test failures.
6a: bu build'de rapor yok (çalışmadı veya yarıda kaldı).
6b: bu build'de rapor yok (çalışmadı veya yarıda kaldı).
```

## AI yorumu, doğrulanmadı

> Model `qwen3:4b-instruct` yalnızca yukarıdaki özeti gördü. Yorum yanlış olabilir ve build sonucunu etkilemez.

- **Olası neden:** Parola politikası doğrulama mantığı, boşluk içeren parolayı reddetmek zorunda ama 'en az 8 karakter' mesajı ile yanlış bir hata mesajı döndürüyor. Aynı şekilde, 8 karakterden fazla bir parola için 'en az 8 karakter' hatası veriliyor, bu, doğrulama kuralının yanlış uygulandığını gösteriyor. Bu, PasswordPolicy sınıfındaki validate metodu ve hata mesajı üretimi ile ilgili bir kod hatası olabilir.
- **İlk bakılacak yer:** PasswordPolicyTest.java dosyasında 71. satırındaki shouldRejectPasswordMadeOfSpaces metodu ve 26. satırındaki shouldAcceptPasswordInsideLimits metodu, beklenen davranışla çakışıyor. İlk olarak 71. satırındaki test, boşluklardan oluşan parolayı reddetmek zorunda, ancak hata mesajı 'en az 8 karakter olmalıdır' olarak geliyor. Bu, doğrudan PasswordPolicy sınıfının doğrulama mantığında bir hata olduğunu gösteriyor.

- 25 sn, prompt 769 token, cevap 269 token
- Model bellekten çıkarıldı (/api/ps ile doğrulandı).
