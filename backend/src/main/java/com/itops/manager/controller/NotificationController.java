package com.itops.manager.controller;

import com.itops.manager.dto.NotificationDtos.AuditItem;
import com.itops.manager.dto.NotificationDtos.GenerateResult;
import com.itops.manager.dto.NotificationDtos.NotificationItem;
import com.itops.manager.dto.NotificationDtos.UnreadCount;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.NotificationService;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * /notifications: tüm roller, yalnızca kendi bildirimleri. POST /notifications/generate: yalnızca ADMIN.
 * /audit-logs: yalnızca ADMIN (salt okunur).
 */
@RestController
@RequestMapping("/api/v1")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/notifications")
    public PageResponse<NotificationItem> list(@AuthenticationPrincipal AuthenticatedUser caller,
                                               @RequestParam(required = false) Boolean unread,
                                               @RequestParam(required = false) String severity,
                                               @RequestParam(required = false) String type, Pageable pageable) {
        return service.list(caller, unread, severity, type, pageable);
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal AuthenticatedUser caller) {
        return service.unread(caller);
    }

    @PatchMapping("/notifications/{id:\\d+}/read")
    public UnreadCount markRead(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Long id) {
        return service.markRead(caller, id);
    }

    @PostMapping("/notifications/read-all")
    public UnreadCount markAllRead(@AuthenticationPrincipal AuthenticatedUser caller) {
        return service.markAllRead(caller);
    }

    @PostMapping("/notifications/generate")
    public GenerateResult generate(@AuthenticationPrincipal AuthenticatedUser caller) {
        return service.generateNow(caller);
    }

    @GetMapping("/audit-logs")
    public PageResponse<AuditItem> audit(@RequestParam(required = false) Integer actorUserId,
                                         @RequestParam(required = false) String action,
                                         @RequestParam(required = false) String entityType,
                                         @RequestParam(required = false) Long entityId,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         Pageable pageable) {
        return service.audit(actorUserId, action, entityType, entityId, from, to, pageable);
    }

    @GetMapping("/audit-logs/entity-types")
    public List<String> entityTypes() {
        return service.auditEntityTypes();
    }
}
