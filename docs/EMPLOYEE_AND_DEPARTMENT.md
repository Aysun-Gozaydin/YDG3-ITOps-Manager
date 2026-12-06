# Çalışan ve Departman Modülü

Bu modül `departments` ve `employees` tablolarını REST API üzerinden yönetir. Katmanlar şunlardır: Controller → Service → Repository → JPA → PostgreSQL. API'de Entity değil, DTO döner. Fiziksel silme yoktur, kayıtlar pasifleştirilir.

## 1. Dosyalar

| Katman | Dosya |
|---|---|
| Entity (önceden vardı) | `entity/Department.java`, `entity/Employee.java` |
| Repository | `DepartmentRepository`, `EmployeeRepository` (filtreli liste, zimmet kontrolü), `UserRepository` (iki yeni sorgu) |
| Service | `DepartmentService`, `EmployeeService`, `LastAdminGuard` (`UserService`'ten taşındı) |
| Controller | `DepartmentController`, `EmployeeController` |
| DTO | `DepartmentRequest/Response`, `EmployeeCreateRequest`, `EmployeeUpdateRequest`, `EmployeeResponse`, `ActiveStatusRequest` |
| Hata | `exception/DatabaseErrorMapper.java` (DB kısıt/trigger hatası → anlamlı mesaj) |
| Güvenlik | `config/SecurityConfig.java` (yeni URL kuralları) |

## 2. Yetki matrisi

| İşlem | ADMIN | IT_STAFF | EMPLOYEE |
|---|---|---|---|
| `GET /api/v1/departments`, `GET /api/v1/departments/{id}` | ✅ | ✅ | ✅ |
| `POST/PUT/PATCH /api/v1/departments...` | ✅ | ❌ 403 | ❌ 403 |
| `GET /api/v1/employees` (liste) | ✅ | ✅ | ❌ 403 |
| `GET /api/v1/employees/{id}` | ✅ | ✅ | yalnızca **kendi** kaydı (başkası 403) |
| `POST/PUT/PATCH /api/v1/employees...` | ✅ | ❌ 403 | ❌ 403 |
| `DELETE` | yok (405) | yok | yok |

Rol kontrolü iki yerde yapılır:
- **URL bazlı** (`SecurityConfig`): hangi rolün hangi endpoint'e girebileceği.
- **Satır bazlı** (`EmployeeService.get`): EMPLOYEE yalnızca kendi kaydını görebilir. Kullanıcının kimliği istemcinin gönderdiği bilgiden değil, token'dan alınır.

**Karar: EMPLOYEE departman listesini görebilir.** Gerekçeler:
1. Departman adı ve açıklaması kişisel veri değildir, kurumun yapısını gösterir. CLAUDE.md'deki "çalışan başkasının verisini göremez" kuralı kişisel kayıtlar içindir.
2. Çalışan kendi kaydındaki departmanı ve ileride talep formlarında departman adını görmelidir.
3. `DepartmentResponse` içinde çalışan sayısı gibi kurumsal rapor verisi **bilerek yoktur**. Böylece "çalışan kurumsal rapora giremez" kuralı bozulmaz.

## 3. İş kuralları ve nerede korundukları

| Kural | DB | Service | Hata |
|---|---|---|---|
| Departman adı tekil | `uq_departments_name` | ön kontrol | 409 "Bu isimde bir departman zaten var" |
| E-posta tekil | `uq_employees_email` | ön kontrol (küçültmeden sonra) | 409 "Bu e-posta adresi başka bir çalışana kayıtlı" |
| E-posta küçük harf | `ck_employees_email_lowercase` | `EmailNormalizer` (`Locale.ROOT`) | (normalde oluşmaz) 400 |
| E-posta değiştirilemez | — | `EmployeeUpdateRequest`'te alan yok | gövdedeki `email` yok sayılır |
| Zimmetli çalışan pasife alınamaz | `fn_employees_deactivate` | ön kontrol (`hasActiveAssignment`) | 409 "Zimmetli cihazı olan çalışan pasife alınamaz..." |
| Pasife alınan çalışanın hesabı DISABLED olur | `fn_employees_deactivate` | **Java tekrar yapmaz** | — |
| Son aktif ADMIN'in çalışan kaydı pasife alınamaz | — | `LastAdminGuard` | 409 "...son aktif ADMIN..." |
| Aktif çalışanı olan departman pasife alınamaz | — | `DepartmentService` | 409 |
| Pasif departmana çalışan eklenemez / taşınamaz | — | `DepartmentService.loadActive` | 409 |
| Pasif departmandaki çalışan aktifleştirilemez | — | `EmployeeService` | 409 |
| Fiziksel silme yok | `trg_employees_no_delete` (çalışan) | endpoint yok | 405 |

**Neden hem ön kontrol hem DB?** Service kuralı önceden kontrol eder ve anlamlı bir mesaj döner. DB ise son savunma hattıdır. İki istek aynı anda gelirse ön kontrol ikisinde de geçebilir. O durumda DB hatayı yakalar, `GlobalExceptionHandler` da `DatabaseErrorMapper` ile hatayı aynı anlamlı mesaja çevirir. Örnek:

```
PostgreSQL: duplicate key value violates unique constraint "uq_employees_email"
API:        409 {"message": "Bu e-posta adresi başka bir çalışana kayıtlı"}
```

Eşleme, sürücünün mesajındaki kısıt adına (`"uq_employees_email"`) veya hatayı atan trigger fonksiyonunun adına (`fn_employees_deactivate(`) bakar. Tanınmayan bir ihlalde eski genel mesaj döner: "İşlem veritabanı bütünlük kuralına takıldı". Veritabanının iç mesajı istemciye gösterilmez.

**Neden "son aktif ADMIN" kontrolü burada da gerekiyor?** Çalışan pasife alınınca trigger bağlı hesabı DISABLED yapar. Bu çalışan sistemdeki tek ADMIN ise sistem yöneticisiz kalır. `UserService`'teki kontrol bu yüzden `LastAdminGuard` sınıfına taşındı ve iki servis de onu kullanıyor.

## 4. Tek güncelleme mantığı

`PUT /api/v1/users/{id}` ve `PUT /api/v1/employees/{id}` aynı alanları (ad, soyad, telefon, unvan) günceller. Bu alanların kuralı tek bir yerde tanımlı: `EmployeeService.applyProfile`. Değerler kırpılır, boş telefon veya unvan `NULL` olur.

```
UserService.update  ──┐
                      ├──> EmployeeService.applyProfile(employee, ad, soyad, telefon, unvan)
EmployeeService.update┘    (+ yalnızca bu endpoint: departman, işe giriş tarihi)
```

## 5. Endpoint'ler ve örnek istek/cevaplar

Bütün isteklerde `Authorization: Bearer <token>` başlığı gerekir.

### Departman oluşturma (ADMIN)

```http
POST /api/v1/departments
{"name": "Muhasebe", "description": "Mali işler"}
```
```json
201 Created
{"departmentId": 6, "name": "Muhasebe", "description": "Mali işler", "active": true,
 "createdAt": "2026-11-15T16:30:00Z"}
```

### Departman listesi (tüm roller)

`GET /api/v1/departments` hepsini, `GET /api/v1/departments?active=true` yalnızca aktifleri döner.

### Departman güncelleme ve pasifleştirme (ADMIN)

```http
PUT /api/v1/departments/6
{"name": "Muhasebe ve Finans", "description": null}

PATCH /api/v1/departments/6/status
{"active": false}
```
Departmanda aktif çalışan varsa:
```json
409 {"status": 409, "error": "Conflict",
     "message": "Aktif çalışanı olan departman pasife alınamaz; önce çalışanları başka departmana taşıyın veya pasife alın",
     "path": "/api/v1/departments/6/status"}
```

### Çalışan oluşturma (ADMIN)

```http
POST /api/v1/employees
{"departmentId": 1, "firstName": "Işıl", "lastName": "Kaya", "email": "ISIL.Kaya@itops.local",
 "phone": "0532 000 00 00", "jobTitle": "Uzman", "hireDate": "2024-01-15"}
```
```json
201 Created
{"employeeId": 11, "departmentId": 1, "departmentName": "Bilgi Teknolojileri",
 "firstName": "Işıl", "lastName": "Kaya", "email": "isil.kaya@itops.local",
 "phone": "0532 000 00 00", "jobTitle": "Uzman", "hireDate": "2024-01-15", "active": true,
 "createdAt": "...", "updatedAt": "..."}
```
E-posta `Locale.ROOT` ile küçültülür: `ISIL` → `isil`. Türkçe locale kullanılsaydı sonuç `ısil` olurdu. Çalışan oluşturmak hesap açmaz. Hesap ayrıca `POST /api/v1/users` ile açılır.

Doğrulama hatası örneği:
```json
400 {"message": "Doğrulama hatası",
     "fieldErrors": {"departmentId": "Departman zorunludur", "email": "Geçerli bir e-posta adresi girin"}}
```

### Çalışan listesi (ADMIN, IT_STAFF)

```http
GET /api/v1/employees                         -> hepsi
GET /api/v1/employees?departmentId=1          -> departmana göre
GET /api/v1/employees?active=false            -> pasifler
GET /api/v1/employees?departmentId=1&active=true
```
Liste soyad ve ada göre sıralanır. Departman bilgisi aynı sorguda `join fetch` ile gelir, bu yüzden N+1 sorgu sorunu oluşmaz.

### Tek çalışan

```http
GET /api/v1/employees/11
```
EMPLOYEE rolündeki bir kullanıcı başka bir çalışanın kaydını isterse:
```json
403 {"message": "Yalnızca kendi çalışan kaydınızı görebilirsiniz"}
```

### Çalışan güncelleme (ADMIN)

```http
PUT /api/v1/employees/11
{"departmentId": 2, "firstName": "Işıl", "lastName": "Demir", "phone": "", "jobTitle": "Kıdemli Uzman",
 "hireDate": "2024-01-15"}
```
Bu istekte `email` alanı yoktur. Gönderilse bile yok sayılır.

### Çalışan aktif/pasif (ADMIN)

```http
PATCH /api/v1/employees/11/status
{"active": false}
```
- Başarılıysa 200 döner. Bağlı kullanıcı hesabı **otomatik DISABLED** olur (DB trigger'ı). Çalışanın eski token'ı bir sonraki istekte 401 alır.
- Çalışanın iade edilmemiş zimmeti varsa 409: "Zimmetli cihazı olan çalışan pasife alınamaz; önce cihazların iadesi alınmalı".
- Çalışan son aktif ADMIN ise 409.
- `{"active": true}` çalışanı yeniden aktif yapar ama **hesabı açmaz**. Admin hesabı ayrıca `PATCH /api/v1/users/{id}/status` ile `ACTIVE` yapar.

## 6. Testler

| Test sınıfı | Tür | Sayı | Neyi doğrular |
|---|---|---|---|
| `DepartmentServiceTest` | Mockito | 7 | ad tekilliği, kırpma, aktif çalışanlı departman, pasif departman |
| `EmployeeServiceTest` | Mockito | 12 | e-posta küçültme (`Işıl`/`ISIL`), e-posta değişmez, satır bazlı görünürlük, zimmet, son ADMIN, trigger'a bırakma |
| `DatabaseErrorMapperTest` | birim | 2 | kısıt/trigger adı → mesaj, bilinmeyen ihlalde iç mesajın gizlenmesi |
| `EmployeeDepartmentWebMvcTest` | `@WebMvcTest` | 10 | 3 rolün yetki matrisi, 401/403/405, doğrulama 400, gövdedeki e-postanın yok sayılması |
| `EmployeeDepartmentIntegrationTest` | `iots_manager_test` + `@Transactional` | 10 | uçtan uca akış, gerçek trigger'lar (zimmet engeli, hesabın DISABLED olması), DB hatalarının gerçek PostgreSQL mesajıyla eşlenmesi |

Entegrasyon testi şöyle çalışır:
- Başlamadan önce `current_database() = 'iots_manager_test'` olduğunu doğrular, değilse hiçbir şey yazmadan durur.
- DB hatası beklenen SQL'leri bir SAVEPOINT içinde çalıştırır. Böylece test transaction'ı bozulmaz.
- Test bitince tüm değişiklikler geri alınır.

Çalıştırma (2026-11-15): `mvn -o clean test` → `Tests run: 102, Failures: 0, Errors: 0, Skipped: 0`. Öncekiler 61, yeniler 41. Çalıştırmadan sonra `iots_manager_test` içinde `employees` ve `departments` tablolarında 0 satır kaldı.

## 7. Sınırlar

- Audit log yazımı yok (final). Çalışan veya departman değişiklikleri henüz `audit_logs` tablosuna yazılmıyor.
- `updated_by_id` bu tablolarda bulunmadığı için doldurulmuyor.
- Sayfalama (pagination) yok. Liste tüm kayıtları döner, ödev ölçeği için yeterli.
- Departman adı tekilliği büyük/küçük harfe duyarlıdır (DB `UNIQUE` ile aynı): "Muhasebe" ve "muhasebe" ayrı kayıt sayılır.
- EMPLOYEE başka bir çalışanın kaydını isteyince 404 değil 403 alır. Bu, o numarada bir kaydın var olduğunu belli eder (bilinçli tercih: anlaşılır hata mesajı).
- Eşzamanlı iki "son ADMIN'i pasifleştir" isteği `LastAdminGuard` içinde satır kilidiyle sıraya girer. Bu senaryo otomatik testte denenmedi.
