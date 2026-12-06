package com.itops.manager.dto;

import com.itops.manager.entity.SpecType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Kategori, tedarikçi ve satın alma DTO'lari. */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryItem(Integer categoryId, String name, SpecType specType, Integer maintenanceIntervalDays,
                               long assetCount) {
    }

    /** POST/PUT /api/v1/asset-categories. spec_type kategoride cihaz varken değiştirilemez. */
    public record CategoryRequest(
            @NotBlank(message = "Kategori adı zorunludur") @Size(max = 100, message = "Ad en fazla 100 karakter") String name,
            @NotNull(message = "Teknik özellik türü zorunludur") SpecType specType,
            @Positive(message = "Bakım aralığı pozitif olmalı") Integer maintenanceIntervalDays) {
    }

    public record SupplierItem(Integer supplierId, String name, String contactName, String phone, String email,
                               String address, boolean active, long purchaseCount, OffsetDateTime createdAt) {
    }

    public record SupplierRequest(
            @NotBlank(message = "Tedarikçi adı zorunludur") @Size(max = 150, message = "Ad en fazla 150 karakter") String name,
            @Size(max = 100, message = "Yetkili adı en fazla 100 karakter") String contactName,
            @Size(max = 30, message = "Telefon en fazla 30 karakter") String phone,
            @Email(message = "Geçerli bir e-posta girin") @Size(max = 255, message = "E-posta en fazla 255 karakter") String email,
            @Size(max = 255, message = "Adres en fazla 255 karakter") String address,
            Boolean active) {
    }

    public record PurchaseItem(Integer purchaseId, Integer supplierId, String supplierName, String invoiceNumber,
                               LocalDate purchaseDate, String notes, long assetCount, BigDecimal totalAmount,
                               String createdByName, OffsetDateTime createdAt) {
    }

    public record PurchaseAsset(Integer assetId, String assetTag, String categoryName, String brand, String model,
                                BigDecimal purchasePrice, String status) {
    }

    public record PurchaseDetail(PurchaseItem purchase, List<PurchaseAsset> assets) {
    }

    /** POST /api/v1/purchases (ADMIN). Fatura dosyası yüklenmez; yalnızca numara. */
    public record PurchaseRequest(
            @NotNull(message = "Tedarikçi zorunludur") Integer supplierId,
            @NotBlank(message = "Fatura numarası zorunludur") @Size(max = 50, message = "Fatura no en fazla 50 karakter") String invoiceNumber,
            @NotNull(message = "Satın alma tarihi zorunludur") LocalDate purchaseDate,
            @Size(max = 255, message = "Not en fazla 255 karakter") String notes) {
    }
}
