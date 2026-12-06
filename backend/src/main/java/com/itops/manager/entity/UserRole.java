package com.itops.manager.entity;

/**
 * users.role değerleri. Veritabanında VARCHAR(20) + CHECK (ck_users_role);
 * buradaki adlar CHECK listesiyle birebir aynı olmalıdır.
 */
public enum UserRole {
    ADMIN,
    IT_STAFF,
    EMPLOYEE
}
