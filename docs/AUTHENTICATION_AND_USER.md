# Kimlik Doğrulama ve Kullanıcı Modülü

Bu belge, kullanıcı yönetimi ile giriş (login) sisteminin nasıl çalıştığını anlatır. Görev tanımı `ASAMA2_GOREV.md` dosyasındadır.

## 1. Authentication ve Authorization farkı

- **Authentication (kimlik doğrulama):** "Sen kimsin?" sorusunun cevabıdır. Kullanıcı e-posta ve parolasıyla giriş yapar, sistem ona bir token verir.
- **Authorization (yetkilendirme):** "Bunu yapmaya iznin var mı?" sorusunun cevabıdır. Örneğin bir EMPLOYEE giriş yapmış olsa bile `GET /api/v1/users` isteğine 403 alır.

Kısaca: kimlik doğrulanamazsa **401**, kimlik doğru ama yetki yoksa **403** döner.

## 2. JWT nasıl çalışır?

JWT (JSON Web Token), noktayla ayrılmış üç parçadan oluşur: `başlık.içerik.imza`.

- **İçerik:** Bizim token'da yalnızca kullanıcı numarası (`sub` = `user_id`), üretilme zamanı (`iat`) ve bitiş zamanı (`exp`) bulunur.
- **İmza:** Sunucu, içeriği `JWT_SECRET` ile HMAC-SHA algoritmasıyla imzalar. İçerikte tek bir karakter değişirse imza tutmaz ve token reddedilir.
- **Kullanım:** İstemci token'ı her istekte `Authorization: Bearer <token>` başlığıyla gönderir.

**Bu projeye özgü karar:** Token'a rol veya hesap durumu yazılmaz. `JwtAuthenticationFilter` her istekte kullanıcıyı veritabanından yeniden okur. Bunun sonucunda:
- hesabı DISABLED yapılan,
- çalışanı pasife alınan,
- kilitlenen

kullanıcının token'ı **hemen** geçersiz olur. Rol değişikliği de bir sonraki istekte etkili olur.

| Ayar | Ortam değişkeni | Varsayılan |
|---|---|---|
| İmza anahtarı | `JWT_SECRET` (en az 32 bayt) | yok; tanımlı değilse uygulama başlamaz |
| Token süresi | `JWT_EXPIRATION` (örnek: `30m`, `1h`) | 30 dakika |

Secret kaynak koda ve dosyaya yazılmaz, loglanmaz. Testler her çalıştırmada rastgele bir secret üretir.

**Kütüphane seçimi: jjwt 0.12.6.** Yalnızca kendi ürettiğimiz token'ı imzalayıp doğruluyoruz. Spring'in `oauth2-resource-server` modülü dış kimlik sağlayıcılar için tasarlanmış ve Nimbus kütüphanesini de getiriyor; bu iş için gereksiz.

## 3. BCrypt neden kullanılır?

Parola veritabanına **düz metin olarak değil**, BCrypt ile hash'lenmiş olarak yazılır. Örnek: `$2a$10$...`.

BCrypt'in üç özelliği burada işe yarar:
- **Tuz (salt):** Her hash rastgele bir tuz içerir. Aynı parolanın iki hash'i bile birbirinden farklıdır.
- **Bilinçli yavaşlık:** Maliyet katsayısı (`10`) tahmin saldırılarını pahalı hale getirir.
- **Geri çevrilemez:** Hash'ten parola elde edilmez. Giriş sırasında yalnızca `matches()` ile karşılaştırma yapılır.

Veritabanı da bu kuralı korur: `ck_users_password_bcrypt` CHECK kısıtı, BCrypt biçiminde olmayan bir değerin yazılmasını reddeder.

Parola kuralı: en az 8 karakter, en fazla 72 **bayt**. 72 bayt BCrypt'in üst sınırıdır. Türkçe karakterler UTF-8'de 2 bayt tuttuğu için karakter değil bayt sayılır.

## 4. Spring Security nasıl çalışır?

Her istek, controller'a ulaşmadan önce bir filtre zincirinden geçer:

```
İstek -> JwtAuthenticationFilter -> yetki kuralları (SecurityConfig) -> Controller -> Service -> Repository
```

1. `JwtAuthenticationFilter` başlıktaki token'ı `JwtService` ile doğrular (imza ve süre).
2. Kullanıcıyı `AppUserDetailsService.loadUserById` ile veritabanından yükler.
3. Hesap ACTIVE durumdaysa, bağlı çalışan aktifse ve hesap kilitli değilse kullanıcıyı `SecurityContext`'e koyar. Aksi halde istek kimliksiz devam eder.
4. `SecurityConfig` içindeki kurallar endpoint'e göre karar verir. Karar 401 ya da 403 olursa JSON biçiminde bir hata cevabı döner.

Oturum (session) ve çerez kullanılmaz (`STATELESS`). Bu yüzden CSRF koruması kapalıdır.

## 5. User Entity ve DTO arasındaki fark

- **Entity (`User`):** `users` tablosunun birebir Java karşılığıdır. `password_hash`, `failed_login_attempts`, `locked_until` gibi iç alanları da taşır.
- **DTO (`UserResponse` ve diğerleri):** API'nin dışarıya verdiği ya da dışarıdan aldığı veridir. `UserResponse` bu hassas alanları **hiç içermez**. Böylece bir alanı yanlışlıkla API'den sızdırmak mümkün olmaz.

Şemayla ilgili not: `users` tablosunda e-posta veya kullanıcı adı kolonu yoktur. **Giriş adı `employees.email`'dir**, bu yüzden arama yalnızca e-postayla yapılır. E-posta, Türkçe locale tuzağına düşmemek için `toLowerCase(Locale.ROOT)` ile küçük harfe çevrilir. Türkçe locale'de `"I".toLowerCase()` sonucu `"ı"` olur ve eşleşme bozulurdu.

## 6. Kullanıcı kayıt ve onay süreci

```
Çalışan /register  -> PENDING --(Admin: status=ACTIVE)----> ACTIVE
                          \----(Admin: status=DISABLED)---> DISABLED (reddedildi)
Admin POST /users  -> ACTIVE + must_change_password = true
```

**Kayıt (`/register`):** E-posta, mevcut bir `employees` kaydıyla eşleştirilir. Çalışan yoksa, pasifse ya da zaten bir hesabı varsa hiçbir şey yazılmaz. Cevap **her durumda aynıdır** (202). Böylece hangi e-postaların sistemde kayıtlı olduğu dışarıdan öğrenilemez.

**Onay:** `PATCH /users/{id}/status` ile `ACTIVE` yapılır. Onaylayan kişi olarak işlemi yapan Admin `approved_by_id` alanına yazılır. Kendi hesabını onaylamak yasaktır. Bu kural veritabanında `fn_users_guard` trigger'ı tarafından da zorlanır.

**Ret:** `PATCH /users/{id}/status` ile `DISABLED` yapılır. Şemada ayrı bir REJECTED durumu yoktur. Reddedilen hesap, `approved_at IS NULL` olmasından tanınır.

**Admin'in oluşturduğu hesap:** Hesap doğrudan ACTIVE başlar. Onaylayan olarak hesabı oluşturan Admin yazılır. Kullanıcı ilk girişte parolasını değiştirmek zorundadır.

**Sınır (yalnızca Service zorluyor):** Hiç onaylanmamış (reddedilmiş) bir hesap sonradan `ACTIVE` yapılırsa, işlemi yapan Admin onaylayan olarak yazılır. **Veritabanı trigger'ı bunu zorlamıyor, yalnızca Service zorluyor.** `fn_users_guard` yalnızca PENDING → ACTIVE geçişini denetler; DISABLED → ACTIVE geçişini denetlemez.

**Son ADMIN koruması:** Sistemdeki son aktif ADMIN pasifleştirilemez ve rolü düşürülemez (409). Kontrol sırasında aktif ADMIN satırları kilitlenir (`SELECT ... FOR UPDATE`). Böylece iki Admin aynı anda birbirini pasifleştirmeye çalışsa bile kural bozulmaz. Bu koruma da veritabanında değil, yalnızca Service'tedir.

**Silme:** Kullanıcı silinmez; `trg_users_no_delete` trigger'ı silmeyi engeller. Silme endpoint'i de yoktur.

## 7. Login sürecinin adımları

1. E-posta küçük harfe çevrilir ve kullanıcı aranır. Kullanıcı bulunamazsa, yanıt süresi ele vermesin diye yine bir sahte BCrypt karşılaştırması yapılır.
2. `locked_until` gelecekteyse giriş reddedilir. Süre geçmişse kilit kendiliğinden kalkar ve sayaç sıfırlanır.
3. Parola yanlışsa `failed_login_attempts` bir artırılır. Sayaç sınıra ulaşınca hesap kilitlenir (varsayılan 5 deneme, 15 dakika).
4. Hesap PENDING ya da DISABLED ise, veya bağlı çalışan pasifse giriş reddedilir.
5. Giriş başarılıysa sayaç sıfırlanır, `last_login_at` yazılır ve token döner.

**Hata mesajı:** Bütün başarısızlık nedenlerinde istemci **aynı** 401 mesajını alır: "E-posta veya parola hatalı ya da hesap kullanıma açık değil". Gerçek neden (`LoginFailedException.Reason`) yalnızca testlerde kontrol edilir.

**Sayacın kaybolmaması:** Başarısız deneme bir istisna fırlatır. Normalde istisna transaction'ı geri alır ve sayaç artışı da kaybolurdu. Bunu önlemek için `login` metodu `@Transactional(noRollbackFor = LoginFailedException.class)` ile işaretlidir.

**Ayarlar:** Kilit sınırı ve süresi `application.properties` dosyasındaki `app.security.login.max-failed-attempts` ve `app.security.login.lock-duration` değerleriyle değiştirilebilir.

**İlk giriş:** `must_change_password = true` olan bir kullanıcının token'ı yalnızca şu üç endpoint'te çalışır:
- `GET /auth/me`
- `POST /auth/change-password`
- `POST /auth/logout`

Diğer bütün isteklere 403 ve "Devam etmeden önce parolanızı değiştirmelisiniz" mesajı döner. Parola değişince aynı token tam yetkiyle çalışmaya başlar, çünkü bayrak her istekte veritabanından okunur.

**Logout (durumsuz):** Sunucu token'ı iptal etmez; istemci token'ı siler. **Sınır:** Token, süresi dolana kadar (varsayılan 30 dk) teknik olarak geçerli kalır. Şemada token kara listesi tablosu yoktur. Bellekte tutulan bir kara liste ise uygulama yeniden başlayınca silinirdi. Hesap DISABLED yapılırsa veya kilitlenirse token yine de hemen geçersiz olur (bkz. bölüm 2).

## 8. Rol bazlı yetkilendirme

| Endpoint | ADMIN | IT_STAFF | EMPLOYEE | Token'sız |
|---|---|---|---|---|
| `POST /api/v1/auth/login`, `/register` | ✓ | ✓ | ✓ | ✓ |
| `GET /api/v1/auth/me`, `PUT /api/v1/auth/me` | ✓ | ✓ | ✓ | 401 |
| `POST /api/v1/auth/change-password`, `/logout` | ✓ | ✓ | ✓ | 401 |
| `GET /api/v1/users`, `GET /api/v1/users/{id}` | ✓ | ✓ (salt okunur) | 403 | 401 |
| `POST /api/v1/users`, `PUT /api/v1/users/{id}` | ✓ | 403 | 403 | 401 |
| `PATCH /api/v1/users/{id}/status`, `/role` | ✓ | 403 | 403 | 401 |
| `GET /api/health` | ✓ | ✓ | ✓ | ✓ |
| Tanımsız diğer yollar | ✓ | ✓ | ✓ | 401 |

Kurallar backend'de, `SecurityConfig` içinde uygulanır; frontend'de gizlemek yetmez. Controller'lar işlemi yapan kişinin kimliğini (`adminId`, kendi `userId`'si) **token'dan** alır, istek gövdesinden almaz. Bu yüzden bir çalışan `PUT /auth/me` ile başkasının profilini değiştiremez.

## 9. Endpointler ve örnek istek/cevaplar

Bütün hata cevapları aynı biçimdedir:

```json
{"timestamp":"2026-11-15T12:45:44+03:00","status":401,"error":"Unauthorized",
 "message":"Kimlik doğrulaması gerekli veya token geçersiz","path":"/api/v1/users"}
```

Doğrulama hatalarında bu yapıya ek olarak `"fieldErrors": {"email": "E-posta zorunludur"}` alanı bulunur.

### Login

```http
POST /api/v1/auth/login
{"email": "ayse.celik@itops.local", "password": "..."}
```

```json
200 {"accessToken":"eyJ...","tokenType":"Bearer","expiresInSeconds":1800,"role":"EMPLOYEE","mustChangePassword":false}
401 {"status":401,"message":"E-posta veya parola hatalı ya da hesap kullanıma açık değil", ...}
```

### Register

```http
POST /api/v1/auth/register
{"email": "burak.arslan@itops.local", "password": "en-az-8-karakter"}
```

```json
202 {"message":"Başvurunuz alındıysa Admin onayından sonra giriş yapabilirsiniz"}
```

### Profil, parola, logout

- `GET /api/v1/auth/me` → 200 `UserResponse`
- `PUT /api/v1/auth/me` → gövde `{"phone": "0532 000 00 00"}`, cevap 200 `UserResponse`. Yalnızca telefon değişir.
- `POST /api/v1/auth/change-password` → gövde `{"currentPassword": "...", "newPassword": "..."}`, cevap 204. Mevcut parola yanlışsa veya yeni parola eskisiyle aynıysa 400.
- `POST /api/v1/auth/logout` → 204.

### Kullanıcı yönetimi

```http
GET /api/v1/users
```

`UserResponse` örneği (parola hash'i, sayaç ve kilit alanları yoktur):

```json
200 [{"userId":4,"employeeId":4,"email":"ayse.celik@itops.local","firstName":"Ayşe","lastName":"Çelik",
      "phone":"0532 000 00 04","jobTitle":"Muhasebe Uzmanı","role":"EMPLOYEE","accountStatus":"ACTIVE",
      "mustChangePassword":false,"lastLoginAt":null,"approvedById":1,"approvedAt":"...","createdAt":"..."}]
```

```http
POST /api/v1/users
{"employeeId": 11, "role": "IT_STAFF", "temporaryPassword": "Gecici-Parola-1"}
```

- **201:** Hesap `accountStatus=ACTIVE`, `mustChangePassword=true` ile açılır. `approvedById` = oluşturan Admin.
- **404:** Çalışan yok. **409:** Çalışan pasif ya da zaten bir hesabı var.

```http
PUT /api/v1/users/{id}
{"firstName": "Ayşe", "lastName": "Işık", "phone": "0532...", "jobTitle": "Analist"}
```

- **200:** Bağlı `employees` kaydı güncellenir. E-posta, departman ve aktiflik bu endpoint'te değişmez; bunlar Employee modülünün işidir.

```http
PATCH /api/v1/users/{id}/status
{"status": "ACTIVE"}
```

veya `{"status": "DISABLED"}`:

- PENDING → ACTIVE onay, PENDING → DISABLED ret anlamına gelir.
- **400:** `PENDING` gönderildi (hesap PENDING durumuna geri alınamaz).
- **409:** Kendini onaylama, pasif çalışanın hesabını açma veya son ADMIN'i pasifleştirme denemesi.

```http
PATCH /api/v1/users/{id}/role
{"role": "IT_STAFF"}
```

- **409:** Son aktif ADMIN'in rolünü düşürme denemesi.
- **400:** Geçersiz rol adı (örneğin `"SUPERUSER"`).

## 10. İlk ADMIN parolası

Örnek veride (`06_sample_data.sql`) ADMIN'in `password_hash` değeri internette dolaşan bir örnek hash'tir; gerçek parola olarak kullanılmamalıdır. Gerçek parola şöyle ayarlanır:

1. `backend` klasöründe, etkileşimli bir terminalde hash üretme aracı çalıştırılır. Bu araç bir API endpoint'i değildir, veritabanına bağlanmaz ve parolayı gizli girdi olarak okur:

   ```bash
   mvn -q -o compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt
   java -cp "target/classes:$(cat target/cp.txt)" com.itops.manager.tools.PasswordHashTool
   ```

2. Araç yalnızca hash'i yazdırır. Bu hash ile `UPDATE users SET password_hash = '<hash>', must_change_password = true WHERE ...` çalıştırılır. Böylece Admin ilk girişte parolasını yeniden değiştirir.

## 11. Testler

Komut: `mvn test`. Entegrasyon testleri yalnızca **`iots_manager_test`** veritabanında çalışır (`src/test/resources/application-test.properties`). Her test `@Transactional` olduğu için test bitince değişiklikler geri alınır. Her testin başında bağlanılan veritabanının adı kontrol edilir; `iots_manager_test` değilse test hemen durur.

| Test sınıfı | Tür | Kapsam |
|---|---|---|
| `JwtServiceTest` | birim | kısa secret reddi, token gidiş-dönüş, süresi dolmuş/oynanmış/başka anahtarla imzalanmış token |
| `AuthServiceTest` | Mockito | başarılı giriş, hatalı parola, bulunamayan kullanıcı, sayaç artışı, 5. denemede kilit, kilidin kendiliğinden açılması, PENDING/DISABLED/pasif çalışan, Türkçe locale, kayıt, BCrypt biçimi, parola değiştirme, profil |
| `UserServiceTest` | Mockito | onay/ret, kendini onaylayamama, DISABLED→ACTIVE'de onaylayanın yazılması, son ADMIN koruması, oluşturma, güncelleme |
| `SecurityWebMvcTest` | `@WebMvcTest` | 401/403, rol matrisi, `must_change_password` kısıtı, tüm nedenlerde aynı login mesajı, hassas alanların yokluğu, doğrulama hataları |
| `AuthIntegrationTest` | PostgreSQL | kayıt→onay→giriş akışı, Admin'in oluşturduğu kullanıcı→parola değişimi, kilidin kalıcılığı (`noRollbackFor`), pasif çalışanın token'ının hemen düşmesi, trigger'ların (onay, silme, bcrypt CHECK) gerçekten çalışması |
| `ItOpsManagerApplicationTests` | context | `ddl-auto=validate`: `User` entity'si şemayla uyumlu |

## 12. Sınırlar ve sonraki aşamaya kalanlar

- **Audit log:** Login, logout, rol ve durum değişiklikleri `audit_logs` tablosuna **yazılmalı**, ancak bu aşamada kapsam dışıdır. Eylem listesi CHECK kısıtına bağlıdır ve audit için ayrı bir uygulama DB rolü planlanmıştır.
- **Logout:** Durumsuzdur; token kalan süresi boyunca geçerli kalır (bkz. bölüm 7).
- **Parola değişince eski token'lar:** Parola değişince eski token'lar iptal edilmez. Token'ı iptal etmek için şemada kullanılabilecek bir alan yok.
- **Eşzamanlı yanlış parola denemeleri:** Aynı anda gelen yanlış parola denemelerinde sayaç bir eksik artabilir; satır kilidi kullanılmıyor. Kilit yine de birkaç deneme sonra devreye girer.
- **Admin işlemleri:** Admin'in kilitli hesabı elle açması ve parola sıfırlama akışı (`password_reset_requested_at`) bu aşamada yok.
- **Kullanıcı adı:** Kullanıcı adıyla arama yapılamıyor; şemada böyle bir kolon yok, giriş adı e-postadır.
- **Satır bazlı görünürlük:** "Çalışan yalnızca kendi cihazını görür" gibi kurallar, ilgili modüller yazıldıkça Service katmanında eklenecek.
