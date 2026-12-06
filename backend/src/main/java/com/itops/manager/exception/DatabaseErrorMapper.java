package com.itops.manager.exception;

import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Veritabanı kural ihlalini (UNIQUE, CHECK, FK, trigger) kullanıcının anlayacağı bir API hatasına çevirir.
 *
 * NEDEN VAR? İş kurallarının çoğu veritabanında (kısıt ve trigger) korunur ve Java'da tekrar yazılmaz.
 * Kural ihlal edilince PostgreSQL İngilizce/teknik bir hata atar. Bu sınıf o hatayı Türkçe bir mesaja ve
 * doğru HTTP koduna (400 / 409) çevirir. Böylece kural tek yerde (DB'de) yaşar, mesaj tek yerde (burada) üretilir.
 *
 * NASIL TANIR? PostgreSQL hata mesajında ihlal edilen kısıtın adı veya hatayı atan trigger fonksiyonunun adı geçer:
 *   ERROR: duplicate key value violates unique constraint "uq_employees_email"     -> kısıt adı
 *   ERROR: Çalışan 12 pasife alınamaz ... Where: PL/pgSQL function fn_employees_deactivate() -> fonksiyon adı
 * RULES tablosu bu adları (veya trigger mesajındaki ayırt edici bir parçayı) Türkçe mesaja eşler.
 * Sürücü sınıfına (PSQLException) derleme zamanında bağlı kalmamak için mesaj metni kullanılır;
 * kısıt/fonksiyon adları bizim şemamızdadır ve testlerle sabitlenmiştir.
 *
 * ADIMLAR (map metodu):
 *   1) Hata zincirinin en içteki mesajı alınır.
 *   2) RULES sırayla taranır; anahtar mesajda geçiyorsa o kuralın HTTP kodu ve mesajı döner.
 *   3) Eşleşme yoksa SQLState koduna göre genel bir mesaj döner (23505 = tekillik, 23503 = FK, ...).
 * Tanımadığımız ihlalde genel mesaj döner; veritabanı iç mesajı istemciye YANSITILMAZ (bilgi sızdırmamak için).
 */
public final class DatabaseErrorMapper {

    static final String GENERIC_MESSAGE = "İşlem veritabanı bütünlük kuralına takıldı";

    private record Rule(HttpStatus status, String message) {
    }

    /** Anahtar: kısıt adı (tırnak içinde aranır) veya "fn_...(" biçimindeki trigger fonksiyonu. */
    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    static {
        // departments
        RULES.put("\"uq_departments_name\"", new Rule(HttpStatus.CONFLICT, "Bu isimde bir departman zaten var"));
        RULES.put("\"ck_departments_not_blank\"", new Rule(HttpStatus.BAD_REQUEST, "Departman adı boş olamaz"));
        // employees
        RULES.put("\"uq_employees_email\"", new Rule(HttpStatus.CONFLICT, "Bu e-posta adresi başka bir çalışana kayıtlı"));
        RULES.put("\"ck_employees_email_lowercase\"", new Rule(HttpStatus.BAD_REQUEST, "E-posta küçük harfle kaydedilmelidir"));
        RULES.put("\"ck_employees_not_blank\"", new Rule(HttpStatus.BAD_REQUEST, "Ad, soyad ve e-posta boş olamaz"));
        RULES.put("\"fk_employees_department\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen departman bulunamadı"));
        RULES.put("fn_employees_deactivate(", new Rule(HttpStatus.CONFLICT,
                "Zimmetli cihazı olan çalışan pasife alınamaz; önce cihazların iadesi alınmalı"));
        // users (mevcut modül; önceden genel mesaja düşüyordu)
        RULES.put("\"uq_users_employee\"", new Rule(HttpStatus.CONFLICT, "Bu çalışanın zaten bir kullanıcı hesabı var"));
        RULES.put("fn_users_guard(", new Rule(HttpStatus.CONFLICT,
                "Hesap durumu değiştirilemedi: çalışan pasif veya geçerli bir ADMIN onayı yok"));
        // assets
        RULES.put("\"uq_assets_asset_tag\"", new Rule(HttpStatus.CONFLICT, "Bu demirbaş etiketi başka bir cihazda kullanılıyor"));
        RULES.put("\"uq_assets_serial\"", new Rule(HttpStatus.CONFLICT, "Bu seri numarası başka bir cihaza kayıtlı"));
        RULES.put("\"ck_assets_not_blank\"", new Rule(HttpStatus.BAD_REQUEST, "Etiket, marka, model ve seri numarası boş olamaz"));
        RULES.put("\"ck_assets_warranty_pair\"", new Rule(HttpStatus.BAD_REQUEST,
                "Garanti başlangıç ve bitiş tarihi birlikte girilmeli veya ikisi de boş bırakılmalı"));
        RULES.put("\"ck_assets_warranty_order\"", new Rule(HttpStatus.BAD_REQUEST,
                "Garanti bitiş tarihi başlangıç tarihinden önce olamaz"));
        RULES.put("\"fk_assets_category\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen kategori bulunamadı"));
        RULES.put("\"fk_assets_department\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen departman bulunamadı"));
        RULES.put("fn_assets_guard(", new Rule(HttpStatus.CONFLICT, "Emekliye ayrılmış (RETIRED) cihazın durumu değiştirilemez"));
        RULES.put("fn_check_asset_consistency(", new Rule(HttpStatus.CONFLICT,
                "Cihaz durumu zimmet/bakım kayıtlarıyla tutarsız olurdu; işlem geri alındı"));
        // asset_categories / suppliers / purchases
        RULES.put("\"uq_asset_categories_name\"", new Rule(HttpStatus.CONFLICT, "Bu isimde bir kategori zaten var"));
        RULES.put("\"ck_asset_categories_not_blank\"", new Rule(HttpStatus.BAD_REQUEST, "Kategori adı boş olamaz"));
        RULES.put("\"ck_asset_categories_interval\"", new Rule(HttpStatus.BAD_REQUEST, "Bakım aralığı pozitif bir gün sayısı olmalıdır"));
        RULES.put("\"uq_suppliers_name\"", new Rule(HttpStatus.CONFLICT, "Bu isimde bir tedarikçi zaten var"));
        RULES.put("\"ck_suppliers_email_lowercase\"", new Rule(HttpStatus.BAD_REQUEST, "Tedarikçi e-postası küçük harfle kaydedilmelidir"));
        RULES.put("\"uq_purchases_supplier_invoice\"", new Rule(HttpStatus.CONFLICT, "Bu tedarikçiye ait aynı fatura numarası zaten kayıtlı"));
        RULES.put("\"fk_assets_purchase\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen satın alma kaydı bulunamadı"));
        RULES.put("\"fk_purchases_supplier\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen tedarikçi bulunamadı"));
        // teknik özellik / konum
        RULES.put("\"ck_computer_specs_kind\"", new Rule(HttpStatus.BAD_REQUEST, "Bilgisayar türü LAPTOP, DESKTOP veya SERVER olmalıdır"));
        RULES.put("\"fk_computer_specs_asset\"", new Rule(HttpStatus.BAD_REQUEST, "Bu cihazın kategorisi bilgisayar özelliği taşımaz"));
        RULES.put("\"fk_printer_specs_asset\"", new Rule(HttpStatus.BAD_REQUEST, "Bu cihazın kategorisi yazıcı özelliği taşımaz"));
        RULES.put("\"fk_network_device_specs_asset\"", new Rule(HttpStatus.BAD_REQUEST, "Bu cihazın kategorisi ağ cihazı özelliği taşımaz"));
        RULES.put("\"fk_monitor_specs_asset\"", new Rule(HttpStatus.BAD_REQUEST, "Bu cihazın kategorisi monitör özelliği taşımaz"));
        RULES.put("\"uq_location_current_asset\"", new Rule(HttpStatus.CONFLICT, "Cihazın konumu aynı anda başka bir işlemle değişti; tekrar deneyin"));
        RULES.put("fn_location_guard(", new Rule(HttpStatus.CONFLICT, "Konum geçmişi değiştirilemez; yeni konum ekleyin"));
        // zimmet / iade / devir (trigger mesaj parçaları; aynı fonksiyon farklı nedenlerle hata atar)
        RULES.put("\"uq_assignments_active_asset\"", new Rule(HttpStatus.CONFLICT, "Bu cihazın zaten aktif bir zimmeti var (çift zimmet engellendi)"));
        RULES.put("zimmetlenemez: durumu", new Rule(HttpStatus.CONFLICT, "Cihaz zimmetlenemez: yalnızca AVAILABLE (kullanılabilir) durumdaki cihaz zimmetlenebilir"));
        RULES.put("ortak kullanım cihazıdır", new Rule(HttpStatus.CONFLICT, "Ortak kullanım (departmana ait) cihaz kişiye zimmetlenemez"));
        RULES.put("Pasif çalışana", new Rule(HttpStatus.CONFLICT, "Pasif çalışana zimmet yapılamaz"));
        RULES.put("Aktif zimmet bulunamadı", new Rule(HttpStatus.CONFLICT, "Bu zimmet zaten iade edilmiş veya bulunamadı"));
        RULES.put("Devredilecek aktif zimmet yok", new Rule(HttpStatus.CONFLICT, "Cihazın devredilecek aktif zimmeti yok"));
        RULES.put("\"ck_assignments_damage_required\"", new Rule(HttpStatus.BAD_REQUEST, "Hasarlı (DAMAGED) iadede hasar açıklaması zorunludur"));
        RULES.put("\"ck_assignments_ack\"", new Rule(HttpStatus.BAD_REQUEST, "Teslim onayı zimmet tarihinden önce olamaz"));
        RULES.put("fn_assignments_guard_update(", new Rule(HttpStatus.CONFLICT, "İade edilmiş zimmet kaydı değiştirilemez"));
        // destek talepleri
        RULES.put("Geçersiz talep durum geçişi", new Rule(HttpStatus.CONFLICT, "Bu durum geçişine izin verilmiyor"));
        RULES.put("talepler yeniden açılmaz", new Rule(HttpStatus.CONFLICT, "Kapatılmış talep değiştirilemez; talepler yeniden açılmaz"));
        RULES.put("Pasif çalışan (", new Rule(HttpStatus.CONFLICT, "Pasif çalışan destek talebi açamaz"));
        RULES.put("\"ck_tickets_resolution_note\"", new Rule(HttpStatus.BAD_REQUEST, "Çözüm/kapanış açıklaması zorunludur"));
        RULES.put("\"ck_tickets_assignee_required\"", new Rule(HttpStatus.BAD_REQUEST, "İşleme alınan veya beklemedeki talebin atanmış bir BT personeli olmalıdır"));
        RULES.put("\"fk_tickets_asset\"", new Rule(HttpStatus.BAD_REQUEST, "Belirtilen cihaz bulunamadı"));
        RULES.put("\"ck_comments_not_blank\"", new Rule(HttpStatus.BAD_REQUEST, "Yorum boş olamaz"));
        RULES.put("aktif bir IT_STAFF kullanıcısı değil", new Rule(HttpStatus.BAD_REQUEST, "Yalnızca aktif BT personeline (IT_STAFF) atama yapılabilir"));
        // arıza / bakım / garanti servisi
        RULES.put("\"fk_faults_ticket\"", new Rule(HttpStatus.BAD_REQUEST, "Bağlanan talep aynı cihaza ait olmalıdır"));
        RULES.put("\"ck_faults_resolution_note\"", new Rule(HttpStatus.BAD_REQUEST, "Kapatılan arıza için sonuç açıklaması zorunludur"));
        RULES.put("\"fk_maintenance_ticket\"", new Rule(HttpStatus.BAD_REQUEST, "Bağlanan talep aynı cihaza ait olmalıdır"));
        RULES.put("\"fk_maintenance_fault\"", new Rule(HttpStatus.BAD_REQUEST, "Bağlanan arıza kaydı aynı cihaza ait olmalıdır"));
        RULES.put("\"uq_maintenance_open_asset\"", new Rule(HttpStatus.CONFLICT, "Bu cihazda zaten açık (devam eden/bekleyen) bir bakım var"));
        RULES.put("Geçersiz bakım durum geçişi", new Rule(HttpStatus.CONFLICT, "Bu bakım durum geçişine izin verilmiyor"));
        RULES.put("Kapanmış bakım kaydı", new Rule(HttpStatus.CONFLICT, "Tamamlanmış veya iptal edilmiş bakım kaydı değiştirilemez"));
        RULES.put("Emekli (RETIRED) cihaz için bakım", new Rule(HttpStatus.CONFLICT, "Emekli cihaz için bakım başlatılamaz"));
        RULES.put("\"ck_maintenance_dates\"", new Rule(HttpStatus.BAD_REQUEST, "Bitiş tarihi başlangıç tarihinden önce olamaz"));
        RULES.put("\"fk_wsr_ticket\"", new Rule(HttpStatus.BAD_REQUEST, "Bağlanan talep aynı cihaza ait olmalıdır"));
        RULES.put("\"ck_wsr_returned_consistency\"", new Rule(HttpStatus.BAD_REQUEST, "Sonuçlanan servis kaydında dönüş tarihi zorunludur (gönderildi durumunda boş olmalı)"));
        RULES.put("\"ck_wsr_dates\"", new Rule(HttpStatus.BAD_REQUEST, "Dönüş tarihi gönderim tarihinden önce olamaz"));
        RULES.put("fn_warranty_service_guard(", new Rule(HttpStatus.BAD_REQUEST, "Gönderim tarihi garanti süresi dışında; kayıt garanti kapsamında işaretlenemez"));
        // salt-ekleme tabloları
        RULES.put("fn_block_modification(", new Rule(HttpStatus.CONFLICT, "Geçmiş ve denetim kayıtları değiştirilemez veya silinemez"));
        // silinemeyen kayıtlar
        RULES.put("fn_block_delete(", new Rule(HttpStatus.CONFLICT, "Bu kayıt silinemez; pasifleştirme kullanın"));
    }

    private DatabaseErrorMapper() {
    }

    /**
     * Yalnızca "kural ihlali" türündeki DB hatalarını çevirir; diğerleri (ör. bağlantı koptu) için null döner
     * ve olağan 500 akışı çalışır. SQLState sınıfları: 23 = bütünlük ihlali, P0 = trigger'ın RAISE EXCEPTION'ı,
     * 22 = geçersiz veri (biçim, taşma).
     */
    public static ApiException mapOrNull(Throwable ex) {
        SQLException sql = findSqlException(ex);
        if (sql == null) {
            return null;
        }
        String state = sql.getSQLState() == null ? "" : sql.getSQLState();
        if (!(state.startsWith("23") || state.startsWith("P0") || state.startsWith("22"))) {
            return null;
        }
        return map(ex);
    }

    /** Sınıf açıklamasındaki 3 adım: en içteki mesaj -> RULES eşleşmesi -> SQLState'e göre genel mesaj. */
    public static ApiException map(Throwable ex) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(ex);
        String text = cause.getMessage() == null ? "" : cause.getMessage();
        for (Map.Entry<String, Rule> entry : RULES.entrySet()) {
            if (text.contains(entry.getKey())) {
                return new ApiException(entry.getValue().status(), entry.getValue().message());
            }
        }
        SQLException sql = findSqlException(ex);
        String state = sql == null || sql.getSQLState() == null ? "" : sql.getSQLState();
        return switch (state) {
            case "23505" -> new ApiException(HttpStatus.CONFLICT, "Bu kayıt zaten var (tekillik kuralı)");
            case "23503" -> new ApiException(HttpStatus.CONFLICT, "İlişkili kayıt bulunamadı veya kayıt başka kayıtlarca kullanılıyor");
            case "23502" -> new ApiException(HttpStatus.BAD_REQUEST, "Zorunlu bir alan boş bırakıldı");
            case "22P02", "22007", "22008", "22003", "22001" ->
                    new ApiException(HttpStatus.BAD_REQUEST, "Geçersiz değer biçimi (ör. IP/MAC adresi, tarih veya sayı)");
            default -> new ApiException(HttpStatus.CONFLICT, GENERIC_MESSAGE);
        };
    }

    /** Spring/Hibernate hataları birbirini sarar; zincirde SQLState taşıyan ilk SQLException aranır. */
    private static SQLException findSqlException(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return null;
    }
}
