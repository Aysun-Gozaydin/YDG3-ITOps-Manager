package com.itops.manager.service;

import com.itops.manager.dto.AssetDtos.SpecRequest;
import com.itops.manager.entity.SpecType;
import com.itops.manager.exception.ApiException;

import java.time.LocalDate;
import java.util.stream.Stream;

/**
 * Cihaz isteklerinin doğrulama kuralları (AssetService'ten ayrıldı, böylece servis yalnızca akışı anlatır).
 *
 * Garanti kuralı veritabanında da vardır (ck_assets_warranty_pair, ck_assets_warranty_order); burada tekrar
 * kontrol edilmesinin tek amacı kullanıcıya veritabanı hatası yerine anlaşılır bir 400 mesajı vermektir.
 * Teknik özelliğin zorunlu alanı (ör. bilgisayar türü) ise yalnızca burada denetlenir.
 */
final class AssetValidation {

    static final String DUPLICATE_TAG = "Bu demirbaş etiketi başka bir cihazda kullanılıyor";
    static final String DUPLICATE_SERIAL = "Bu seri numarası başka bir cihaza kayıtlı";

    private AssetValidation() {
    }

    /** Garanti başlangıç ve bitişi ya birlikte girilir ya da ikisi de boştur; bitiş başlangıçtan önce olamaz. */
    static void validateWarranty(LocalDate start, LocalDate end) {
        if ((start == null) != (end == null)) {
            throw ApiException.badRequest("Garanti başlangıç ve bitiş tarihi birlikte girilmeli veya ikisi de boş bırakılmalı");
        }
        if (start != null && end.isBefore(start)) {
            throw ApiException.badRequest("Garanti bitiş tarihi başlangıç tarihinden önce olamaz");
        }
    }

    /** İstekte en az bir teknik özellik değeri var mı? (Hiç değer yoksa özellik satırı yazılmaz.) */
    static boolean hasSpecValues(SpecRequest r) {
        return r != null && Stream.of(r.computerKind(), r.cpu(), r.ramGb(), r.storageGb(), r.storageType(), r.osName(),
                r.osVersion(), r.printerType(), r.color(), r.duplex(), r.ipAddress(), r.deviceType(), r.portCount(),
                r.macAddress(), r.firmwareVersion(), r.screenSizeInch(), r.resolution(), r.panelType())
                .anyMatch(v -> v != null && !(v instanceof String s && s.isBlank()));
    }

    /**
     * Kategori türüne göre zorunlu teknik özellik alanı.
     * Örnek: bilgisayar için computerKind (LAPTOP/DESKTOP/SERVER), monitör için ekran boyutu zorunludur.
     * Boş istek (hiç değer yok) geçerlidir: özellik yazılmaz.
     */
    static void validateSpecs(SpecType type, SpecRequest r) {
        if (!hasSpecValues(r)) {
            return;
        }
        String missing = switch (type) {
            case COMPUTER -> blank(r.computerKind()) ? "Bilgisayar türü (computerKind) zorunludur" : null;
            case PRINTER -> blank(r.printerType()) ? "Yazıcı türü (printerType) zorunludur" : null;
            case NETWORK -> blank(r.deviceType()) ? "Ağ cihazı türü (deviceType) zorunludur" : null;
            case MONITOR -> r.screenSizeInch() == null ? "Ekran boyutu (screenSizeInch) zorunludur" : null;
            case NONE -> "Bu cihazın kategorisi teknik özellik taşımaz";
        };
        if (missing != null) {
            throw ApiException.badRequest(missing);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
