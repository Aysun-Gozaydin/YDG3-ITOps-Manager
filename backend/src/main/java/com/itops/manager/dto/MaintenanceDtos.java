package com.itops.manager.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Bakım, arıza ve garanti servis DTO'lari. Enum değerleri DB CHECK listeleriyle aynı. */
public final class MaintenanceDtos {

    private MaintenanceDtos() {
    }

    public static final String M_STATUS = "PLANNED|IN_PROGRESS|WAITING|COMPLETED|CANCELLED";
    public static final String M_TYPE = "PREVENTIVE|CORRECTIVE";
    public static final String F_STATUS = "OPEN|INVESTIGATING|RESOLVED|UNRESOLVED";
    public static final String F_TYPE = "HARDWARE|SOFTWARE|NETWORK|OTHER";
    public static final String SEVERITY = "LOW|MEDIUM|HIGH|CRITICAL";
    public static final String W_STATUS = "COMPLETED|REJECTED";

    // ------------------------------------------------------------------ bakım

    public record MaintenanceItem(
            Integer maintenanceId, Integer assetId, String assetTag, String assetModel, String maintenanceType,
            String status, LocalDate scheduledDate, LocalDate startedDate, LocalDate completedDate,
            Integer assignedToId, String assigneeName, BigDecimal cost, boolean coveredByWarranty,
            String serviceProvider, String description, String partsReplaced, Integer ticketId, Integer faultId,
            boolean overdue, OffsetDateTime updatedAt) {
    }

    public record StatusHistoryItem(Long historyId, String oldStatus, String newStatus, String changedByName,
                                    OffsetDateTime changedAt) {
    }

    public record MaintenanceDetail(MaintenanceItem maintenance, List<StatusHistoryItem> history) {
    }

    /** POST /api/v1/maintenance. Bakım PLANNED olarak açılır; atanan aktif IT_STAFF olmalı (DB). */
    public record MaintenanceCreateRequest(
            @NotNull(message = "Cihaz zorunludur") Integer assetId,
            @NotBlank(message = "Bakım türü zorunludur") @Pattern(regexp = M_TYPE, message = "Bakım türü PREVENTIVE veya CORRECTIVE olmalı") String maintenanceType,
            @NotNull(message = "Planlanan tarih zorunludur") LocalDate scheduledDate,
            Integer assignedToId,
            Integer ticketId,
            Integer faultId,
            @Size(max = 150, message = "Servis sağlayıcı en fazla 150 karakter") String serviceProvider,
            @Size(max = 5000, message = "Açıklama en fazla 5000 karakter") String description) {
    }

    /** PUT /api/v1/maintenance/{id}: kayıt ayrıntıları (durum hariç). Kapanmış kayıt değişmez (DB). */
    public record MaintenanceUpdateRequest(
            @NotNull(message = "Planlanan tarih zorunludur") LocalDate scheduledDate,
            Integer assignedToId,
            @DecimalMin(value = "0.00", message = "Maliyet negatif olamaz")
            @Digits(integer = 10, fraction = 2, message = "Maliyet en fazla 10 basamak ve 2 ondalık") BigDecimal cost,
            boolean coveredByWarranty,
            @Size(max = 150, message = "Servis sağlayıcı en fazla 150 karakter") String serviceProvider,
            @Size(max = 5000, message = "Açıklama en fazla 5000 karakter") String description,
            @Size(max = 500, message = "Değişen parçalar en fazla 500 karakter") String partsReplaced) {
    }

    /** PATCH /api/v1/maintenance/{id}/status. Geçerli geçişler DB'de (fn_maintenance_guard). */
    public record MaintenanceStatusRequest(
            @NotBlank(message = "Durum zorunludur") @Pattern(regexp = M_STATUS, message = "Durum geçersiz") String status) {
    }

    // ------------------------------------------------------------------ arıza

    public record FaultItem(
            Integer faultId, Integer assetId, String assetTag, String assetModel, Integer ticketId,
            String reportedByName, String faultType, String severity, String description, String cause,
            String actionTaken, String status, OffsetDateTime reportedAt, OffsetDateTime resolvedAt,
            String resolutionNote) {
    }

    public record FaultCreateRequest(
            @NotNull(message = "Cihaz zorunludur") Integer assetId,
            Integer ticketId,
            @Pattern(regexp = F_TYPE, message = "Arıza türü geçersiz") String faultType,
            @Pattern(regexp = SEVERITY, message = "Önem derecesi geçersiz") String severity,
            @NotBlank(message = "Açıklama zorunludur") @Size(max = 5000, message = "Açıklama en fazla 5000 karakter") String description,
            @Size(max = 500, message = "Neden en fazla 500 karakter") String cause) {
    }

    /** PUT /api/v1/faults/{id}: tespit/işlem/sonuç. RESOLVED/UNRESOLVED için sonuç (resolutionNote) zorunlu. */
    public record FaultUpdateRequest(
            @NotBlank(message = "Durum zorunludur") @Pattern(regexp = F_STATUS, message = "Durum geçersiz") String status,
            @Pattern(regexp = SEVERITY, message = "Önem derecesi geçersiz") String severity,
            @Size(max = 500, message = "Neden en fazla 500 karakter") String cause,
            @Size(max = 500, message = "Yapılan işlem en fazla 500 karakter") String actionTaken,
            @Size(max = 1000, message = "Sonuç en fazla 1000 karakter") String resolutionNote) {
    }

    // ------------------------------------------------------------------ garanti servis

    public record WarrantyServiceItem(
            Integer warrantyServiceId, Integer assetId, String assetTag, String assetModel, Integer supplierId,
            String supplierName, Integer ticketId, LocalDate sentDate, LocalDate returnedDate, String status,
            boolean coveredByWarranty, BigDecimal cost, String issueDescription, String resultNote,
            String createdByName, LocalDate warrantyEndDate) {
    }

    public record WarrantyServiceCreateRequest(
            @NotNull(message = "Cihaz zorunludur") Integer assetId,
            Integer supplierId,
            Integer ticketId,
            @NotNull(message = "Gönderim tarihi zorunludur") LocalDate sentDate,
            Boolean coveredByWarranty,
            @DecimalMin(value = "0.00", message = "Maliyet negatif olamaz") BigDecimal cost,
            @NotBlank(message = "Sorun açıklaması zorunludur") @Size(max = 5000, message = "En fazla 5000 karakter") String issueDescription) {
    }

    /** PATCH /api/v1/warranty-services/{id}/complete: servis sonucu (COMPLETED / REJECTED). */
    public record WarrantyServiceCompleteRequest(
            @NotBlank(message = "Sonuç durumu zorunludur") @Pattern(regexp = W_STATUS, message = "Durum COMPLETED veya REJECTED olmalı") String status,
            @NotNull(message = "Dönüş tarihi zorunludur") LocalDate returnedDate,
            @DecimalMin(value = "0.00", message = "Maliyet negatif olamaz") BigDecimal cost,
            @Size(max = 1000, message = "Sonuç notu en fazla 1000 karakter") String resultNote) {
    }
}
