package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/** Destek talebi DTO'lari. Durum/öncelik/kategori değerleri DB CHECK listeleriyle aynı. */
public final class TicketDtos {

    private TicketDtos() {
    }

    public static final String STATUS = "OPEN|IN_PROGRESS|WAITING|RESOLVED|CLOSED";
    public static final String PRIORITY = "LOW|MEDIUM|HIGH|CRITICAL";
    public static final String CATEGORY = "HARDWARE|SOFTWARE|NETWORK|OTHER";
    public static final String TYPE = "INCIDENT|REQUEST";

    public record TicketItem(
            Integer ticketId,
            String title,
            String ticketType,
            String category,
            String priority,
            String status,
            Integer requesterId,
            String requesterName,
            String requesterDepartment,
            Integer assignedToId,
            String assigneeName,
            Integer assetId,
            String assetTag,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            OffsetDateTime resolvedAt,
            Long ageHours) {
    }

    public record CommentItem(Long commentId, Integer authorId, String authorName, String authorRole, String body,
                              OffsetDateTime createdAt) {
    }

    public record HistoryItem(Long historyId, String oldStatus, String newStatus, Integer changedById,
                              String changedByName, OffsetDateTime changedAt) {
    }

    /** Detay: talep + açıklama + çözüm notu + yorumlar + durum geçmişi + çözüm süresi (fn_ticket_resolution_time). */
    public record TicketDetail(
            TicketItem ticket,
            String description,
            String resolutionNote,
            Long resolutionMinutes,
            List<CommentItem> comments,
            List<HistoryItem> history) {
    }

    /**
     * POST /api/v1/tickets. requester = oturumdaki kullanıcı.
     * priority: yalnızca ADMIN/IT_STAFF gönderebilir (EMPLOYEE gönderirse 403; varsayılan MEDIUM).
     * assetId: EMPLOYEE yalnızca kendisine zimmetli cihazı bağlayabilir.
     */
    public record TicketCreateRequest(
            @NotBlank(message = "Başlık zorunludur") @Size(max = 200, message = "Başlık en fazla 200 karakter") String title,
            @Size(max = 5000, message = "Açıklama en fazla 5000 karakter") String description,
            @Pattern(regexp = TYPE, message = "Talep türü INCIDENT veya REQUEST olmalı") String ticketType,
            @Pattern(regexp = CATEGORY, message = "Kategori geçersiz") String category,
            @Pattern(regexp = PRIORITY, message = "Öncelik geçersiz") String priority,
            Integer assetId) {
    }

    /** PATCH /api/v1/tickets/{id}: sınıflandırma (ADMIN/IT_STAFF). Boş alan değişmez. */
    public record TicketTriageRequest(
            @Pattern(regexp = PRIORITY, message = "Öncelik geçersiz") String priority,
            @Pattern(regexp = CATEGORY, message = "Kategori geçersiz") String category,
            @Pattern(regexp = TYPE, message = "Talep türü geçersiz") String ticketType) {
    }

    /** PATCH /api/v1/tickets/{id}/assign. assigneeId NULL = atamayı kaldir (yalnızca OPEN talepte anlamlı). */
    public record TicketAssignRequest(Integer assigneeId) {
    }

    /** PATCH /api/v1/tickets/{id}/status. RESOLVED ve CLOSED için note zorunlu. */
    public record TicketStatusRequest(
            @NotBlank(message = "Durum zorunludur") @Pattern(regexp = STATUS, message = "Durum geçersiz") String status,
            @Size(max = 900, message = "Açıklama en fazla 900 karakter") String note) {
    }

    public record CommentRequest(
            @NotBlank(message = "Yorum boş olamaz") @Size(max = 2000, message = "Yorum en fazla 2000 karakter") String body) {
    }

    /** v_it_staff_workload satırı (atama listesi ve rapor). */
    public record WorkloadItem(Integer employeeId, String staffName, long activeTickets, long highPriorityTickets,
                               long openMaintenance) {
    }
}
