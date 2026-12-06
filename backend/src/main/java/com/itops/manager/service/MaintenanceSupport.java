package com.itops.manager.service;

import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Bakım, arıza ve garanti servis servislerinin ortak küçük yardımcıları. */
final class MaintenanceSupport {

    private MaintenanceSupport() {
    }

    /** Kayıt bağlanacak cihaz var mı? Yoksa 404 (FK hatasından daha anlaşılır bir mesaj). */
    static void requireAsset(AssetRepository assets, Integer assetId) {
        if (!assets.existsById(assetId)) {
            throw ApiException.notFound("Cihaz bulunamadı: " + assetId);
        }
    }

    /** Tutarı audit görüntüsü için sabit ölçekli metne çevirir (1500 ile 1500.00 aynı sayılır). */
    static String money(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
