package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * asset_categories tablosu (database/01_schema.sql, tablo 6).
 * spec_type: cihazın hangi teknik özellik tablosunu kullandığı.
 * maintenance_interval_days: NULL = periyodik bakım yok.
 */
@Entity
@Table(name = "asset_categories")
public class AssetCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "category_id")
    private Integer categoryId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "spec_type", nullable = false, length = 20)
    private SpecType specType = SpecType.NONE;

    @Column(name = "maintenance_interval_days")
    private Integer maintenanceIntervalDays;

    public Integer getCategoryId() { return categoryId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public SpecType getSpecType() { return specType; }
    public void setSpecType(SpecType specType) { this.specType = specType; }

    public Integer getMaintenanceIntervalDays() { return maintenanceIntervalDays; }
    public void setMaintenanceIntervalDays(Integer maintenanceIntervalDays) {
        this.maintenanceIntervalDays = maintenanceIntervalDays;
    }
}
