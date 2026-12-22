# ITOps Manager

Kurumların IT varlıklarını (bilgisayar, yazıcı, sunucu vb.), çalışanlara atamalarını, destek taleplerini ve bakım geçmişini **ilişkisel bir PostgreSQL veritabanında** merkezi olarak yöneten IT operasyon yönetim sistemi.

## Amaç

Sıradan bir CRUD uygulaması değil; asıl odak **gerçek ilişkisel veritabanı kullanımı ve SQL raporlamadır.** Sistem şu tür sorulara SQL ile cevap verecek:

- Kurumda toplam kaç IT varlığı var?
- Hangi departmanda daha fazla cihaz var?
- En çok arıza kaydı olan cihaz hangisi?
- Açık destek talebi sayısı nedir?
- Aylara göre arıza sayısı nasıl değişiyor?
- Ortalama destek talebi çözüm süresi nedir?

## Modüller

Çalışan Yönetimi · IT Varlık Yönetimi · Varlık Atama · Destek Talebi Yönetimi · Bakım Yönetimi · Raporlama

## Teknolojiler

Java 25 · Spring Boot · Spring Web · Spring Data JPA · Hibernate · PostgreSQL · SQL · Maven · VS Code · pgAdmin · Postman · Git/GitHub

## Geliştirme Aşamaları

1. Proje iskeleti
2. Veritabanı tasarımı
3. PostgreSQL bağlantısı
4. Backend geliştirme
5. SQL ve raporlama
6. İleri veritabanı konuları

Ayrıntılar: [docs/GELISTIRME_PLANI.md](docs/GELISTIRME_PLANI.md)

## Çalıştırma

Gereksinimler: Java 25, Maven 3.9+, Node.js 20+, PostgreSQL 14+ (şema kurulu, aşağıya bakın).

**1. Ortam değişkenleri** (parola/secret dosyaya yazılmaz):

```bash
export DB_URL=jdbc:postgresql://localhost:5432/iots_manager   # varsayılan bu
export DB_USERNAME=postgres
export DB_PASSWORD='...'
export JWT_SECRET='en-az-32-baytlik-rastgele-bir-deger......'
```

**2. Backend** (`http://localhost:8080`):

```bash
cd backend
mvn spring-boot:run
curl http://localhost:8080/api/health        # {"status":"UP","database":"iots_manager",...}
```

**3. Frontend** (`http://localhost:5173`; `/api` istekleri Vite proxy ile 8080'e gider, CORS gerekmez):

```bash
cd frontend
npm install
npm run dev          # geliştirme
npm run build        # üretim derlemesi (dist/)
```

Başka bir backend'e yönlendirmek için: `API_TARGET=http://localhost:8081 npm run dev`.

**4. Testler** (test seviyeleri ayrı komutlarla çalışır):

```bash
cd backend
mvn clean test       # birim testleri: veritabanı gerekmez
mvn clean verify     # önce birim, sonra entegrasyon testleri
```

Entegrasyon testleri yalnızca ayrı test veritabanı `iots_manager_test` ile çalışır (01-05 SQL dosyaları yüklü olmalı).
YDG final projesinin test ve CI/CD planı: [docs/YDG_KONTROL_LISTESI.md](docs/YDG_KONTROL_LISTESI.md).

Giriş: ilk ADMIN hesabıyla `POST /api/v1/auth/login`. Rol bazlı ekranlar: ADMIN (her şey + maliyet + denetim kayıtları),
BT personeli (envanter, zimmet, talep, bakım, raporlar), Çalışan (kendi cihazları, zimmetleri, talepleri, bildirimleri).
API referansı: [docs/BACKEND_MODULLERI.md](docs/BACKEND_MODULLERI.md).

## Veritabanı

`database/` dosyalarını boş bir PostgreSQL 16 veritabanında şu sırayla çalıştırın: `01_schema.sql`, `02_indexes.sql`, `03_views.sql`, `04_functions.sql`, `05_triggers.sql`, `06_sample_data.sql`. Testler: `database/tests/vize_db_tests.sql`. Sıfırlama (yalnızca geliştirme): `99_drop_all.sql`. ER diyagramı: [docs/ER_DIYAGRAMI.md](docs/ER_DIYAGRAMI.md).

## Mevcut durum

- Veritabanı: 22 tablo, 9 view, 6 fonksiyon, trigger'lar, 237 SQL testi.
- Backend: JWT + rol bazlı yetki; cihaz (teknik özellik, konum, satın alma), zimmet/iade/devir, destek talebi,
  bakım/arıza/garanti, raporlar, bildirim merkezi (günlük zamanlanmış üretim), denetim kayıtları. 166 otomatik test.
- Frontend: React + Tailwind + Recharts; 3 rol için ayrı dashboard, tüm modül sayfaları, bildirim zili.
- İlerleme, kararlar ve açık sorunlar: [docs/ILERLEME.md](docs/ILERLEME.md). Ana referans: [CLAUDE.md](CLAUDE.md).
