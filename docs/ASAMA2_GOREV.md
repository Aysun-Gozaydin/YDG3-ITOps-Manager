# IOTS Manager – Aşama 2: User & Authentication Modülleri

IOTS Manager projesinin backend geliştirmesine devam ediyoruz. Bu aşamada kullanıcı yönetimi ve kimlik doğrulama sistemini geliştireceğiz.

Öncelikle mevcut backend mimarisini, PostgreSQL şemasını ve dokümantasyonu incele. Önceki aşamada oluşturulan mimariyi koru. Var olan sınıfları ve çalışan kodları gereksiz yere yeniden yazma.

## 1. Kullanıcı rolleri

Sistemde yalnızca üç rol bulunacak:

- ADMIN
- IT_STAFF
- EMPLOYEE

Rol isimlerini veritabanındaki mevcut tasarımla uyumlu kullan. Yeni bir rol sistemi veya gereksiz roller oluşturma.

Yetkiler:

**ADMIN**
- Tüm kullanıcıları görüntüleyebilir.
- Kullanıcı oluşturabilir, güncelleyebilir ve pasifleştirebilir.
- Bekleyen kayıt başvurularını onaylayabilir veya reddedebilir.
- Kullanıcı rollerini yönetebilir.

**IT_STAFF**
- Kendisine tanımlanan kullanıcı ve operasyon yetkileri kapsamında işlem yapabilir.
- Admin yetkilerine sahip olamaz.

**EMPLOYEE**
- Kendi profilini görüntüleyebilir.
- Kendi bilgilerini güncelleyebilir.
- Başka kullanıcıların özel bilgilerine erişemez.

## 2. Kullanıcı Entity ve Repository

Mevcut PostgreSQL tablolarını inceleyerek User Entity sınıfını oluştur.

- Entity alanları gerçek veritabanı kolonlarıyla eşleşmeli.
- Primary Key ve ilişkiler doğru tanımlanmalı.
- Repository üzerinden gerekli kullanıcı sorguları hazırlanmalı.
- E-posta veya kullanıcı adı ile kullanıcı arama desteklenmeli.
- Pasif ve onay bekleyen kullanıcıların durumları yönetilmeli.

Veritabanında bulunmayan kolonları kendiliğinden varsayma. Gereken bir alan eksikse önce raporla ve onay almadan şema değişikliği yapma.

## 3. Güvenli şifre yönetimi

- Şifreler BCrypt ile hashlenerek saklanmalı.
- Hiçbir API şifreyi düz metin olarak döndürmemeli.
- Kullanıcı oluşturma ve şifre değiştirme işlemlerinde güvenli doğrulama yapılmalı.
- İlk girişte şifre değiştirme zorunluluğu desteklenmeli.
- Başarısız giriş denemeleri takip edilmeli.
- Belirlenen başarısız deneme sınırında hesap geçici olarak kilitlenmeli.
- Pasif veya onaylanmamış hesaplar giriş yapamamalı.

Bu özellikler için gereken alanlar mevcut veritabanında yoksa değişiklik yapmadan önce bana bildir.

## 4. Authentication ve JWT

Spring Security ve JWT kullanarak kimlik doğrulama sistemini geliştir.

Aşağıdaki işlemleri gerçekleştir:

- Login
- Logout için uygun token geçersizleştirme yaklaşımı
- JWT üretme
- JWT doğrulama
- Token süresi kontrolü
- Kullanıcı bilgilerini token üzerinden doğrulama
- Yetkisiz erişimleri engelleme

JWT secret değerini kaynak koda yazma. Ortam değişkeninden al.

Gerekli SecurityConfig, JwtService, JwtAuthenticationFilter ve UserDetailsService sınıflarını oluştur.

## 5. API uç noktaları

Aşağıdaki endpointleri REST API standartlarına uygun biçimde oluştur:

**Authentication**
- POST `/api/v1/auth/login`
- POST `/api/v1/auth/register`
- POST `/api/v1/auth/change-password`
- POST `/api/v1/auth/logout`
- GET `/api/v1/auth/me`

**User Management**
- GET `/api/v1/users`
- GET `/api/v1/users/{id}`
- POST `/api/v1/users`
- PUT `/api/v1/users/{id}`
- PATCH `/api/v1/users/{id}/status`
- PATCH `/api/v1/users/{id}/role`

Endpointlerin erişim izinlerini Spring Security üzerinden düzenle.

Kayıt işlemi sonrasında kullanıcı doğrudan sisteme erişememeli. Başvuru Admin onayına düşmeli.

Admin tarafından oluşturulan kullanıcılar için de güvenli ilk giriş ve şifre değiştirme akışını uygula.

## 6. DTO ve doğrulama

Entity nesnelerini doğrudan API üzerinden döndürme.

Gerekli DTO sınıflarını oluştur:

- LoginRequest
- LoginResponse
- RegisterRequest
- UserCreateRequest
- UserUpdateRequest
- UserResponse
- ChangePasswordRequest

Bean Validation kullanarak e-posta, şifre ve zorunlu alan kontrollerini gerçekleştir.

API cevaplarında şifre hash'i, JWT secret veya hassas kullanıcı bilgileri bulunmamalı.

## 7. Testler

JUnit 5 ve Mockito ile testler oluştur.

Özellikle şu durumları test et:

- Başarılı giriş
- Hatalı şifre ile giriş
- Bulunamayan kullanıcı
- Pasif kullanıcının giriş yapamaması
- Onaylanmamış kullanıcının giriş yapamaması
- Başarısız giriş sayısının artması
- Hesabın kilitlenmesi
- JWT doğrulaması
- Yetkisiz rolün endpoint erişiminin engellenmesi
- Admin yetkilerinin çalışması
- Şifrenin BCrypt ile saklanması

Mümkünse mevcut PostgreSQL veritabanıyla entegrasyon testleri de gerçekleştir.

## 8. Güvenlik ve proje kuralları

- Mevcut veritabanını silme veya yeniden oluşturma.
- `ddl-auto=update`, `create` veya `create-drop` kullanma.
- Veritabanı şemasını izinsiz değiştirme.
- Şifre veya JWT secret değerlerini Git'e ekleme.
- Controller içerisinde iş mantığı yazma.
- İş kurallarını Service katmanında tut.
- DTO kullanmadan Entity döndürme.
- Gereksiz bağımlılık ekleme.
- Mevcut mimariyi bozma.

## 9. Dokümantasyon

`docs/AUTHENTICATION_AND_USER.md` dosyasını oluştur.

Şunları anlaşılır Türkçe ile açıkla:

- Authentication ve Authorization farkı
- JWT nasıl çalışır?
- BCrypt neden kullanılır?
- Spring Security nasıl çalışır?
- User Entity ve DTO arasındaki fark
- Kullanıcı kayıt ve onay süreci
- Login sürecinin adımları
- Rol bazlı yetkilendirme
- Oluşturulan endpointler ve örnek istek/cevaplar

## 10. Çalışma sonunda rapor

İşlemler tamamlandığında şu bilgileri raporla:

1. Oluşturulan sınıflar ve görevleri.
2. Eklenen veya değiştirilen dosyalar.
3. Oluşturulan API endpointleri.
4. PostgreSQL ile uyumluluk durumu.
5. JWT ve Spring Security çalışma durumu.
6. Gerçekleştirilen testler ve sonuçları.
7. Çözülemeyen sorunlar.
8. Sonraki geliştirme aşaması için önerin.

**Önemli çalışma yöntemi:** Önce mevcut yapıyı analiz et, ardından bu aşamayı uygula. Testleri gerçekten çalıştır. Başarısız testleri gizleme veya başarılı gösterme. Kapsam dışındaki modüllere geçme. Bu aşamada yalnızca User ve Authentication modüllerini tamamla.