package com.itops.manager.service;

import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.AuditLog;
import com.itops.manager.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Audit log yazımı. Is işlemiyle AYNI transaction'da çalışır (MANDATORY): işlem geri alınırsa
 * audit kaydı da geri alınır; böylece log yalnızca gerçekten olan değişiklikleri gösterir.
 *
 * Değerler JSONB'ye yazılır; tarih gibi tipler çağıran tarafta metne çevrilmelidir
 * (Map içine String, Number, Boolean veya null konur).
 */
@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Integer actorUserId, AuditAction action, String entityType, Number entityId,
                       Map<String, Object> oldValues, Map<String, Object> newValues) {
        auditLogRepository.save(new AuditLog(actorUserId, action, entityType,
                entityId == null ? null : entityId.longValue(), oldValues, newValues));
    }
}
