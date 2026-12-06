package com.itops.manager.service;

import com.itops.manager.dto.NotificationDtos.AuditItem;
import com.itops.manager.dto.NotificationDtos.GenerateResult;
import com.itops.manager.dto.NotificationDtos.NotificationItem;
import com.itops.manager.dto.NotificationDtos.UnreadCount;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.query.NotificationQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Bildirim merkezi ve denetim kayıtları.
 *  - Her kullanıcı yalnızca kendi bildirimlerini görür / okundu yapar (recipient_id = oturumdaki kullanıcı).
 *  - Zamana bağlı bildirimler (garanti 60/30 gün, bakım) her gün fn_generate_due_notifications ile üretilir
 *    (@Scheduled, cron: app.notifications.cron). Fonksiyon idempotent olduğu için tekrar çalışması zararsızdır.
 *  - ADMIN sunum için üretimi elle tetikleyebilir (audit'e yazılır).
 *  - Denetim kayıtları yalnızca ADMIN tarafından okunur; değiştirilemez (DB trigger).
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationQueryRepository q;
    private final AuditLogService audit;

    public NotificationService(NotificationQueryRepository q, AuditLogService audit) {
        this.q = q;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationItem> list(AuthenticatedUser caller, Boolean unread, String severity, String type,
                                               Pageable pageable) {
        return q.list(caller.userId(), unread, severity, type, pageable);
    }

    @Transactional(readOnly = true)
    public UnreadCount unread(AuthenticatedUser caller) {
        return new UnreadCount(q.unreadCount(caller.userId()));
    }

    @Transactional
    public UnreadCount markRead(AuthenticatedUser caller, Long id) {
        if (!q.belongsTo(id, caller.userId())) {
            throw ApiException.notFound("Bildirim bulunamadı: " + id);   // başkasının bildirimi de 404 (varlığı gizlenir)
        }
        q.markRead(id, caller.userId());
        return unread(caller);
    }

    @Transactional
    public UnreadCount markAllRead(AuthenticatedUser caller) {
        q.markAllRead(caller.userId());
        return new UnreadCount(0);
    }

    /** ADMIN: elle üretim (sunum/test için). */
    @Transactional
    public GenerateResult generateNow(AuthenticatedUser caller) {
        int n = q.generateDue();
        audit.record(caller.userId(), AuditAction.CREATE, "notifications", null, null,
                Map.of("trigger", "MANUAL", "created", n));
        return new GenerateResult(n);
    }

    /** Günlük zamanlanmış üretim. actor_user_id NULL = sistem işlemi. */
    @Scheduled(cron = "${app.notifications.cron:0 0 7 * * *}")
    @Transactional
    public void scheduledGenerate() {
        int n = q.generateDue();
        audit.record(null, AuditAction.CREATE, "notifications", null, null, Map.of("trigger", "SCHEDULED", "created", n));
        log.info("Zamanlanmis bildirim uretimi: {} yeni bildirim", n);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditItem> audit(Integer actor, String action, String entity, Long entityId, LocalDate from,
                                         LocalDate to, Pageable pageable) {
        return q.audit(actor, action, entity, entityId, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public List<String> auditEntityTypes() {
        return q.auditEntityTypes();
    }
}
