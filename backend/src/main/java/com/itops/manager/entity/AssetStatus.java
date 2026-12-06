package com.itops.manager.entity;

/**
 * assets.status değerleri (ck_assets_status ile birebir aynı).
 * ASSIGNED ve IN_MAINTENANCE sistem tarafından (zimmet/bakım trigger'lari) atanır;
 * elle yalnızca AVAILABLE, FAULTY, RETIRED seçilebilir (AssetService.changeStatus).
 * RETIRED sonludur (fn_assets_guard).
 */
public enum AssetStatus {
    AVAILABLE,
    ASSIGNED,
    IN_MAINTENANCE,
    FAULTY,
    RETIRED;

    /** Elle (PATCH /assets/{id}/status) seçilebilen hedef durum mu? */
    public boolean isManuallySelectable() {
        return this == AVAILABLE || this == FAULTY || this == RETIRED;
    }
}
