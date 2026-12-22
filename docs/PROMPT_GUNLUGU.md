# Prompt Günlüğü

Bu dosya, projeyi geliştirirken yapay zekâya verilen ve somut bir sonuç doğuran önemli prompt'ları kaydeder.
Prompt'lar konuşmadaki ilk hallerinden daha düzgün ve eksiksiz biçimde yeniden yazılmıştır. Her kayıt, Aysun onayladıktan sonra eklenir.

Kayıt biçimi:

- **Önceki durum:** prompt verilmeden önce proje ne haldeydi?
- **Amaç:** prompt neden verildi, neyi düzeltmesi beklendi?
- **Prompt:** düzenlenmiş metin.
- **Sonuç:** projede ne değişti, nasıl doğrulandı?

---

## 1. Gereksinim analizi ve test seviyelerini ayırma (22.12.2026)

**Önceki durum:** ITOps Manager uygulaması ve testleri hazırdı, ancak birim ve entegrasyon testleri tek komutla birlikte çalışıyordu. CI/CD pipeline'ı, Selenium testi, AI Agent ve deploy yoktu.

**Amaç:** Hocanın gereksinimleriyle mevcut proje arasındaki eksikleri görmek ve projeyi küçük adımlarla ilerletmek.

**Prompt:**

> Hocanın proje duyurusundaki gereksinimleri mevcut projeyle karşılaştır, eksikleri çıkar ve küçük commit'lerle ilerleyen bir plan hazırla. Projenin asıl kısmı testler; test kısımlarını ders konularıyla ilişkilendirerek, benim anlatabileceğim şekilde açıkla.

**Sonuç:** `docs/YDG_KONTROL_LISTESI.md` oluşturuldu. `mvn clean test` birim testlerini, `mvn clean verify` önce birim sonra entegrasyon testlerini çalıştıracak şekilde ayrıldı. Parola kuralı için `PasswordPolicyTest` yazıldı. `mvn clean test` çıktısı: 115 test, hata yok. `mvn clean verify` henüz denenmedi.
