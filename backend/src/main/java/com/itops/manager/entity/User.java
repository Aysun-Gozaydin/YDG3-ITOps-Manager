package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

/**
 * users tablosu (database/01_schema.sql, tablo 3): giriş hesabı + rol.
 *
 * - Giriş adı employees.email'dir; users tablosunda e-posta veya username kolonu YOKTUR.
 * - Çalışan başına en fazla bir hesap (uq_users_employee).
 * - password_hash bcrypt biçimindedir (ck_users_password_bcrypt).
 * - Satır silinemez (trg_users_no_delete); "silme" yerine account_status = DISABLED.
 * - PENDING -> ACTIVE geçişinde approved_by_id başka bir aktif ADMIN olmalıdır (fn_users_guard).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Integer userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false, unique = true)
    private Employee employee;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role = UserRole.EMPLOYEE;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.PENDING;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private OffsetDateTime lockedUntil;

    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    @Column(name = "password_reset_requested_at")
    private OffsetDateTime passwordResetRequestedAt;

    // Onaylayan kullanıcı (users.user_id). Yalnızca kimlik gerektiği için ilişki yerine sayı tutulur.
    @Column(name = "approved_by_id")
    private Integer approvedById;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Generated
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    // INSERT'te DEFAULT now(), UPDATE'te trigger (trg_users_01_updated_at) doldurur.
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Hesap şu an kilitli mi? locked_until geçmişse kilit kendiliğinden kalkmış sayılır. */
    public boolean isLockedAt(OffsetDateTime now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /** ADMIN rolünde, ACTIVE ve çalışanı aktif mi? (son-admin koruması için) */
    public boolean isActiveAdmin() {
        return role == UserRole.ADMIN && accountStatus == AccountStatus.ACTIVE && employee.isActive();
    }

    public Integer getUserId() { return userId; }
    // Yalnızca birim testleri için (veritabanı IDENTITY ile üretir).
    public void setUserId(Integer userId) { this.userId = userId; }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public UserRole getRole() { return role; }
    public void setRole(UserRole role) { this.role = role; }

    public AccountStatus getAccountStatus() { return accountStatus; }
    public void setAccountStatus(AccountStatus accountStatus) { this.accountStatus = accountStatus; }

    public boolean isMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(boolean mustChangePassword) { this.mustChangePassword = mustChangePassword; }

    public int getFailedLoginAttempts() { return failedLoginAttempts; }
    public void setFailedLoginAttempts(int failedLoginAttempts) { this.failedLoginAttempts = failedLoginAttempts; }

    public OffsetDateTime getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(OffsetDateTime lockedUntil) { this.lockedUntil = lockedUntil; }

    public OffsetDateTime getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(OffsetDateTime lastLoginAt) { this.lastLoginAt = lastLoginAt; }

    public OffsetDateTime getPasswordResetRequestedAt() { return passwordResetRequestedAt; }

    public Integer getApprovedById() { return approvedById; }
    public OffsetDateTime getApprovedAt() { return approvedAt; }

    /** approved_by_id ve approved_at birlikte dolu/boş olmalı (ck_users_approval_pair). */
    public void setApproval(Integer approvedById, OffsetDateTime approvedAt) {
        this.approvedById = approvedById;
        this.approvedAt = approvedAt;
    }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
