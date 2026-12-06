package com.itops.manager.dto;

import com.itops.manager.entity.PhysicalCondition;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** Zimmet / iade / devir DTO'lari. */
public final class AssignmentDtos {

    private AssignmentDtos() {
    }

    /** Zimmet kaydı (aktif veya iade edilmiş). returnedAt NULL = aktif. */
    public record AssignmentItem(
            Integer assignmentId,
            Integer assetId,
            String assetTag,
            String categoryName,
            String brand,
            String model,
            String assetStatus,
            Integer employeeId,
            String employeeName,
            String departmentName,
            OffsetDateTime assignedAt,
            String assignedByName,
            PhysicalCondition deliveryCondition,
            OffsetDateTime acknowledgedAt,
            OffsetDateTime returnedAt,
            String returnedByName,
            String returnType,
            PhysicalCondition returnCondition,
            String damageDescription,
            String notes,
            String serialNumber,     // teslim tutanağı için
            String employeeTitle) {  // teslim tutanağı için (unvan)
    }

    /** POST /api/v1/assignments (ADMIN + IT_STAFF). Kurallar DB'de: cihaz AVAILABLE, ortak değil, çalışan aktif. */
    public record AssignRequest(
            @NotNull(message = "Cihaz zorunludur") Integer assetId,
            @NotNull(message = "Çalışan zorunludur") Integer employeeId,
            PhysicalCondition deliveryCondition,
            @Size(max = 255, message = "Not en fazla 255 karakter") String notes) {
    }

    /**
     * POST /api/v1/assignments/{id}/return. Iade sonrası cihaz otomatik AVAILABLE olur (trigger).
     * markFaulty=true: yetkili ayrıca cihazı FAULTY yapar (aynı transaction, ayrı audit kaydı).
     * DAMAGED iadede hasar açıklaması zorunlu (ck_assignments_damage_required).
     */
    public record ReturnRequest(
            @NotNull(message = "İade fiziksel durumu zorunludur") PhysicalCondition returnCondition,
            @Size(max = 500, message = "Hasar açıklaması en fazla 500 karakter") String damageDescription,
            Boolean markFaulty) {
    }

    /** POST /api/v1/assignments/{id}/transfer: iade + yeni zimmet tek transaction (fn_transfer_asset). */
    public record TransferRequest(
            @NotNull(message = "Yeni çalışan zorunludur") Integer newEmployeeId,
            PhysicalCondition condition,
            @Size(max = 500, message = "Hasar açıklaması en fazla 500 karakter") String damageDescription) {
    }
}
