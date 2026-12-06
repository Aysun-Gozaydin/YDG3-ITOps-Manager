package com.itops.manager.service;

import com.itops.manager.dto.AssetDtos.LocationItem;
import com.itops.manager.entity.Asset;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Denetim kaydı (audit_logs) için cihazın "önce / sonra" görüntüleri.
 * audit_logs.old_values ve new_values JSONB sütunlarıdır; bu yüzden değerler JSON'a uygun tiplere
 * (metin, sayı, boolean) çevrilir. Aynı görüntü değişiklik olup olmadığını anlamak için de kullanılır:
 * önce == sonra ise gereksiz bir UPDATE kaydı yazılmaz.
 */
final class AssetSnapshots {

    private AssetSnapshots() {
    }

    /** Cihazın değiştirilebilir alanlarının anlık görüntüsü. */
    static Map<String, Object> of(Asset a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("assetTag", a.getAssetTag());
        m.put("categoryId", a.getCategory().getCategoryId());
        m.put("departmentId", a.getDepartment() == null ? null : a.getDepartment().getDepartmentId());
        m.put("purchaseId", a.getPurchaseId());
        m.put("brand", a.getBrand());
        m.put("model", a.getModel());
        m.put("serialNumber", a.getSerialNumber());
        BigDecimal price = a.getPurchasePrice();
        // Ölçek sabitlenir: 1500 ile 1500.00 aynı değer sayılır (gereksiz UPDATE audit kaydı oluşmaz).
        m.put("purchasePrice", price == null ? null : price.setScale(2, RoundingMode.HALF_UP).toPlainString());
        m.put("warrantyStartDate", a.getWarrantyStartDate() == null ? null : a.getWarrantyStartDate().toString());
        m.put("warrantyEndDate", a.getWarrantyEndDate() == null ? null : a.getWarrantyEndDate().toString());
        m.put("physicalCondition", a.getPhysicalCondition().name());
        m.put("status", a.getStatus().name());
        m.put("notes", a.getNotes());
        return m;
    }

    /** Konum değişikliğinin audit görüntüsü (bina / kat / oda). */
    static Map<String, Object> location(Integer assetId, String building, String floor, String room) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("assetId", assetId);
        m.put("building", building);
        m.put("floor", floor);
        m.put("room", room);
        return m;
    }

    /** Önceki (kapanan) konumun audit görüntüsü; ilk konum kaydında önceki konum yoktur (null). */
    static Map<String, Object> previousLocation(LocationItem previous) {
        if (previous == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("locationId", previous.locationId());
        m.put("building", previous.building());
        m.put("floor", previous.floor());
        m.put("room", previous.room());
        return m;
    }

    /** JDBC'den gelen BigDecimal vb. değerleri JSON'a ve eşitlik karşılaştırmasına uygun biçime çevirir. */
    static Map<String, Object> jsonSafe(Map<String, Object> source) {
        Map<String, Object> out = new LinkedHashMap<>();
        source.forEach((k, v) -> out.put(k, v instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString()
                : v instanceof Number || v instanceof Boolean || v == null ? v : v.toString()));
        return out;
    }
}
