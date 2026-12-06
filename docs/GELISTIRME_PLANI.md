# Geliştirme Planı

**Vize = veritabanı tamam. Final = backend (ve sonrası).** Ayrıntılı kapsam: `CLAUDE.md` bölüm 5.

## Vize (veritabanı)

| İş | Durum |
|---|---|
| Aşama 1: Proje iskeleti | Tamamlandı |
| Aşama 2: Veritabanı tasarımı (22 tablo, ER, kısıtlar, normalizasyon) | Tamamlandı, test edildi (237/237), onay bekliyor |
| View (9), Stored Function (6), Trigger (37 + 3 constraint trigger), Transaction, bütünlük indexleri | Tamamlandı (Aşama 6'dan öne alındı) |
| EXPLAIN ANALYZE ölçümü | Yapıldı (`tests/explain_analyze_demo.sql`) |
| Örnek veri + otomatik testler | Tamamlandı |
| FK/performans indexleri | Bilerek ertelendi; aday liste `02_indexes.sql` sonunda, final'de ölçümle eklenecek |

## Final (backend ve sonrası)

| Aşama | İçerik | Durum |
|---|---|---|
| 3 | PostgreSQL kurulumu, pgAdmin, Spring bağlantısı, Entity'ler (`ddl-auto=validate`) | Bekliyor |
| 4 | Repository/Service/Controller, DTO, CRUD, doğrulama, merkezi hata yönetimi, Postman | Bekliyor |
| 5 | Raporlama API'leri (view'lar üzerinden), JOIN/GROUP BY/HAVING raporları | Bekliyor |
| 6 | Spring Security + JWT, rol bazlı yetki, çalışan yalnızca kendi verisi, audit log yazımı, uygulama DB rolü (audit için yalnızca INSERT/SELECT) | Bekliyor |
| 7 | React (3 dashboard, envanter, zimmet, talepler, bakım takvimi, bildirim, raporlar) | Bekliyor |
| 8 | JUnit/Mockito/entegrasyon testleri, performans indexleri, backup/restore denemesi | Bekliyor |

## Zamanlama değişikliği

Eskiden trigger/view/function/index işleri Aşama 6'daydı ve K1, K2, IT personeli, M2 riski kabul edilmişti. Vize = veritabanı tamam kararıyla bunlar öne alındı; risk kapandı.

## Backend'in yapması gerekenler (veritabanı yapmaz)

- Rol bazlı yetki: yalnızca Admin konum değiştirir; çalışan öncelik belirleyemez; çalışan yalnızca kendi verisini görür.
- `updated_by_id` alanlarını değişikliği yapan kullanıcıyla doldurmak; audit log satırlarını yazmak.
- Yeni konum eklerken Admin kontrolü; manuel durum değişikliklerini audit log'a yazmak.
- `fn_generate_due_notifications` çağrısını günlük zamanlayıcıyla tetiklemek.
- E-postayı `toLowerCase(Locale.ROOT)` ile küçültmek (Türkçe locale tuzağı).

## Çalışma kuralı

Her aşama bittiğinde onay beklenir; sonraki aşamaya kendiliğinden geçilmez.
