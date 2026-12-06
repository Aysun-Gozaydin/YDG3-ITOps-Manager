package com.itops.manager.dto;

import com.itops.manager.entity.AssetCategory;
import com.itops.manager.entity.SpecType;

/** Kategori cevabı (API'ye dönen DTO; entity doğrudan dönmez). */
public record AssetCategoryResponse(Integer categoryId, String name, SpecType specType, Integer maintenanceIntervalDays) {

    public static AssetCategoryResponse from(AssetCategory c) {
        return new AssetCategoryResponse(c.getCategoryId(), c.getName(), c.getSpecType(), c.getMaintenanceIntervalDays());
    }
}
