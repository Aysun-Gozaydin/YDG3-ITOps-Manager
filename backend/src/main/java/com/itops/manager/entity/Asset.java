package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * assets tablosu (database/01_schema.sql, tablo 7): ortak envanter kartı.
 *
 * - spec_type kategorinin spec_type değerinin kopyasıdır; (category_id, spec_type) bileşik FK ile
 *   kategoriyle tutarlı olması DB'de garanti edilir. Service oluşturmada kategoriden kopyalar.
 * - department_id doluysa cihaz ORTAK kullanımdır (kişiye zimmetlenemez); NULL ise kişisel/depoda.
 * - status ve physical_condition zimmet/iade/bakım trigger'lari tarafından da değiştirilir.
 *   @DynamicUpdate: UPDATE yalnızca değişen sütunları yazar; böylece eski (bellekteki) status
 *   değeri trigger'in yazdığı güncel değerin üzerine yazılmaz.
 * - purchase_id: satın alma bağlantısı (düz id). Teknik özellik tabloları AssetSpecRepository (JDBC) ile yazılır.
 * - Cihaz silinmez (trg_assets_no_delete); RETIRED yapılır.
 */
@Entity
@Table(name = "assets")
@DynamicUpdate
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "asset_id")
    private Integer assetId;

    @Column(name = "asset_tag", nullable = false, length = 30)
    private String assetTag;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false, updatable = false)
    private AssetCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "spec_type", nullable = false, length = 20, updatable = false)
    private SpecType specType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    /** Bağlı satın alma (fatura). NULL = bilinmiyor / bağlı değil. */
    @Column(name = "purchase_id")
    private Integer purchaseId;

    @Column(name = "brand", nullable = false, length = 100)
    private String brand;

    @Column(name = "model", nullable = false, length = 100)
    private String model;

    @Column(name = "serial_number", length = 100)
    private String serialNumber;

    @Column(name = "purchase_price", precision = 12, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "warranty_start_date")
    private LocalDate warrantyStartDate;

    @Column(name = "warranty_end_date")
    private LocalDate warrantyEndDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "physical_condition", nullable = false, length = 20)
    private PhysicalCondition physicalCondition = PhysicalCondition.GOOD;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssetStatus status = AssetStatus.AVAILABLE;

    @Column(name = "notes")
    private String notes;

    @Generated
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    // INSERT'te DEFAULT now(), UPDATE'te trigger (trg_assets_01_updated_at) doldurur.
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public Integer getAssetId() { return assetId; }

    public String getAssetTag() { return assetTag; }
    public void setAssetTag(String assetTag) { this.assetTag = assetTag; }

    public AssetCategory getCategory() { return category; }

    /** Kategori yalnızca oluşturmada verilir; spec_type kategoriden kopyalanır. */
    public void setCategory(AssetCategory category) {
        this.category = category;
        this.specType = category.getSpecType();
    }

    public SpecType getSpecType() { return specType; }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }

    public Integer getPurchaseId() { return purchaseId; }
    public void setPurchaseId(Integer purchaseId) { this.purchaseId = purchaseId; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }

    public BigDecimal getPurchasePrice() { return purchasePrice; }
    public void setPurchasePrice(BigDecimal purchasePrice) { this.purchasePrice = purchasePrice; }

    public LocalDate getWarrantyStartDate() { return warrantyStartDate; }
    public void setWarrantyStartDate(LocalDate warrantyStartDate) { this.warrantyStartDate = warrantyStartDate; }

    public LocalDate getWarrantyEndDate() { return warrantyEndDate; }
    public void setWarrantyEndDate(LocalDate warrantyEndDate) { this.warrantyEndDate = warrantyEndDate; }

    public PhysicalCondition getPhysicalCondition() { return physicalCondition; }
    public void setPhysicalCondition(PhysicalCondition physicalCondition) { this.physicalCondition = physicalCondition; }

    public AssetStatus getStatus() { return status; }
    public void setStatus(AssetStatus status) { this.status = status; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
