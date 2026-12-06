package com.itops.manager.dto;

import java.time.OffsetDateTime;
import java.util.Map;

/** Bildirim ve denetim kaydı DTO'lari. */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationItem(Long notificationId, String notificationType, String severity, String title,
                                   String message, Integer assetId, String assetTag, Integer ticketId,
                                   Integer maintenanceId, boolean read, OffsetDateTime readAt, OffsetDateTime createdAt) {
    }

    public record UnreadCount(long unread) {
    }

    public record GenerateResult(int created) {
    }

    public record AuditItem(Long auditId, Integer actorUserId, String actorName, String action, String entityType,
                            Long entityId, Map<String, Object> oldValues, Map<String, Object> newValues,
                            OffsetDateTime createdAt) {
    }
}
