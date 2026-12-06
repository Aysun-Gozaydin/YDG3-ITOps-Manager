package com.itops.manager.dto;

import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.PhysicalCondition;
import com.itops.manager.entity.SpecType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Cihaz modülünün liste/detay/teknik özellik/konum DTO'lari (tek dosyada iç içe record).
 * Fiyat ve maliyet alanları EMPLOYEE'ye NULL gider (kurumsal maliyet verisi).
 */
public final class AssetDtos {

    private AssetDtos() {
    }

    /** Liste satırı: cihaz + su anki sahibi + güncel konum + garanti durumu. */
    public record AssetListItem(
            Integer assetId,
            String assetTag,
            Integer categoryId,
            String categoryName,
            SpecType specType,
            String brand,
            String model,
            String serialNumber,
            AssetStatus status,
            PhysicalCondition physicalCondition,
            Integer departmentId,
            String departmentName,
            Integer holderEmployeeId,
            String holderName,
            String location,
            LocalDate warrantyEndDate,
            String warrantyState) {
    }

    /** Detay: tüm alanlar + satın alma/tedarikçi + sahibi + konum + garanti + teknik özellik. */
    public record AssetDetail(
            Integer assetId,
            String assetTag,
            Integer categoryId,
            String categoryName,
            SpecType specType,
            Integer departmentId,
            String departmentName,
            Integer purchaseId,
            String invoiceNumber,
            LocalDate purchaseDate,
            Integer supplierId,
            String supplierName,
            String brand,
            String model,
            String serialNumber,
            BigDecimal purchasePrice,
            LocalDate warrantyStartDate,
            LocalDate warrantyEndDate,
            String warrantyState,
            Integer warrantyDaysLeft,
            PhysicalCondition physicalCondition,
            AssetStatus status,
            String notes,
            Integer holderEmployeeId,
            String holderName,
            Integer activeAssignmentId,
            OffsetDateTime assignedAt,
            OffsetDateTime acknowledgedAt,
            LocationItem currentLocation,
            BigDecimal totalMaintenanceCost,
            Map<String, Object> specs,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {

        /** Çalışan görünümü: fiyat, maliyet ve satın alma bilgisi yok. */
        public AssetDetail forEmployee() {
            return new AssetDetail(assetId, assetTag, categoryId, categoryName, specType, departmentId, departmentName,
                    null, null, null, null, null, brand, model, serialNumber, null, warrantyStartDate,
                    warrantyEndDate, warrantyState, warrantyDaysLeft, physicalCondition, status, notes,
                    holderEmployeeId, holderName, activeAssignmentId, assignedAt, acknowledgedAt, currentLocation,
                    null, specs, createdAt, updatedAt);
        }
    }

    /** Konum geçmişi satırı. validTo NULL = güncel konum. */
    public record LocationItem(
            Integer locationId,
            String building,
            String floor,
            String room,
            OffsetDateTime validFrom,
            OffsetDateTime validTo,
            Integer changedById,
            String changedByName,
            String note) {
    }

    /** POST /api/v1/assets/{id}/locations (yalnızca ADMIN). Bina/kat/oda ayrı alanlardır. */
    public record LocationRequest(
            @NotBlank(message = "Bina zorunludur") @Size(max = 100, message = "Bina en fazla 100 karakter") String building,
            @Size(max = 20, message = "Kat en fazla 20 karakter") String floor,
            @Size(max = 50, message = "Oda en fazla 50 karakter") String room,
            @Size(max = 255, message = "Not en fazla 255 karakter") String note) {
    }

    /**
     * Teknik özellik (kategorinin spec_type'ina göre ilgili alanlar kullanılır, diğerleri yok sayılır).
     * COMPUTER: computerKind zorunlu. PRINTER: printerType zorunlu. NETWORK: deviceType zorunlu.
     * MONITOR: screenSizeInch zorunlu.
     */
    public record SpecRequest(
            @Pattern(regexp = "LAPTOP|DESKTOP|SERVER", message = "Bilgisayar türü LAPTOP, DESKTOP veya SERVER olmalı") String computerKind,
            @Size(max = 100, message = "İşlemci en fazla 100 karakter") String cpu,
            @Positive(message = "RAM pozitif olmalı") Integer ramGb,
            @Positive(message = "Depolama pozitif olmalı") Integer storageGb,
            @Pattern(regexp = "HDD|SSD|NVME", message = "Depolama türü HDD, SSD veya NVME olmalı") String storageType,
            @Size(max = 50, message = "İşletim sistemi en fazla 50 karakter") String osName,
            @Size(max = 50, message = "Sürüm en fazla 50 karakter") String osVersion,
            @Pattern(regexp = "LASER|INKJET|DOT_MATRIX|MULTIFUNCTION", message = "Yazıcı türü geçersiz") String printerType,
            Boolean color,
            Boolean duplex,
            @Pattern(regexp = "^$|^((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)$|^[0-9a-fA-F:]+$",
                    message = "Geçersiz IP adresi") String ipAddress,
            @Pattern(regexp = "SWITCH|ROUTER|ACCESS_POINT|FIREWALL", message = "Ağ cihazı türü geçersiz") String deviceType,
            @Positive(message = "Port sayısı pozitif olmalı") Integer portCount,
            @Pattern(regexp = "^$|^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$", message = "Geçersiz MAC adresi") String macAddress,
            @Size(max = 50, message = "Firmware en fazla 50 karakter") String firmwareVersion,
            @DecimalMin(value = "0.1", message = "Ekran boyutu pozitif olmalı")
            @Digits(integer = 3, fraction = 1, message = "Ekran boyutu en fazla 3 basamak ve 1 ondalık") BigDecimal screenSizeInch,
            @Size(max = 20, message = "Çözünürlük en fazla 20 karakter") String resolution,
            @Pattern(regexp = "IPS|VA|TN|OLED", message = "Panel türü IPS, VA, TN veya OLED olmalı") String panelType) {
    }

    /** POST /api/v1/assets. specs isteğe bağlı (aynı transaction'da yazılır). */
    public record AssetCreateRequest(
            @NotBlank(message = "Demirbaş etiketi zorunludur") @Size(max = 30, message = "Etiket en fazla 30 karakter") String assetTag,
            @NotNull(message = "Kategori zorunludur") Integer categoryId,
            Integer departmentId,
            Integer purchaseId,
            @NotBlank(message = "Marka zorunludur") @Size(max = 100, message = "Marka en fazla 100 karakter") String brand,
            @NotBlank(message = "Model zorunludur") @Size(max = 100, message = "Model en fazla 100 karakter") String model,
            @Size(max = 100, message = "Seri numarası en fazla 100 karakter") String serialNumber,
            @DecimalMin(value = "0.00", message = "Fiyat negatif olamaz")
            @Digits(integer = 10, fraction = 2, message = "Fiyat en fazla 10 basamak ve 2 ondalık olabilir") BigDecimal purchasePrice,
            LocalDate warrantyStartDate,
            LocalDate warrantyEndDate,
            PhysicalCondition physicalCondition,
            String notes,
            @Valid SpecRequest specs) {
    }

    /** PUT /api/v1/assets/{id}. Kategori ve durum burada değişmez. specs gönderilirse güncellenir. */
    public record AssetUpdateRequest(
            @NotBlank(message = "Demirbaş etiketi zorunludur") @Size(max = 30, message = "Etiket en fazla 30 karakter") String assetTag,
            Integer departmentId,
            Integer purchaseId,
            @NotBlank(message = "Marka zorunludur") @Size(max = 100, message = "Marka en fazla 100 karakter") String brand,
            @NotBlank(message = "Model zorunludur") @Size(max = 100, message = "Model en fazla 100 karakter") String model,
            @Size(max = 100, message = "Seri numarası en fazla 100 karakter") String serialNumber,
            @DecimalMin(value = "0.00", message = "Fiyat negatif olamaz")
            @Digits(integer = 10, fraction = 2, message = "Fiyat en fazla 10 basamak ve 2 ondalık olabilir") BigDecimal purchasePrice,
            LocalDate warrantyStartDate,
            LocalDate warrantyEndDate,
            @NotNull(message = "Fiziksel durum zorunludur") PhysicalCondition physicalCondition,
            String notes,
            @Valid SpecRequest specs) {
    }
}
