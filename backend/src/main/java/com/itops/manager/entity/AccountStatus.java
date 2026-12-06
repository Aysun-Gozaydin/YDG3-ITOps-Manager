package com.itops.manager.entity;

/**
 * users.account_status değerleri (CHECK: ck_users_account_status).
 * PENDING: kayıt olmuş, Admin onayı bekliyor. ACTIVE: giriş yapabilir.
 * DISABLED: pasif veya reddedilmiş başvuru (şemada ayrı REJECTED durumu yok).
 */
public enum AccountStatus {
    PENDING,
    ACTIVE,
    DISABLED
}
