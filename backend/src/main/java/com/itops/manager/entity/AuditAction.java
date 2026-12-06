package com.itops.manager.entity;

/** audit_logs.action değerleri (ck_audit_action ile birebir aynı). */
public enum AuditAction {
    CREATE,
    UPDATE,
    DEACTIVATE,
    STATUS_CHANGE,
    ASSIGN,
    RETURN,
    LOGIN_SUCCESS,
    LOGIN_FAILED,
    PASSWORD_RESET,
    ROLE_CHANGE
}
