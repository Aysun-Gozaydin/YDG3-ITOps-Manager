package com.itops.manager.repository;

import com.itops.manager.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Yalnızca ekleme ve okuma; audit kaydı değiştirilmez/silinmez (entity @Immutable, DB trigger). */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findByEntityTypeAndEntityIdOrderByAuditIdAsc(String entityType, Long entityId);
}
