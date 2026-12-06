package com.itops.manager.service;

import com.itops.manager.dto.UserCreateRequest;
import com.itops.manager.dto.UserResponse;
import com.itops.manager.dto.UserUpdateRequest;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Kullanıcı yönetimi. Okuma: ADMIN + IT_STAFF. Değiştirme: yalnızca ADMIN (SecurityConfig).
 *
 * Veritabanı zaten zorlar (fn_users_guard, CHECK, UNIQUE, silme trigger'i); burada aynı kurallar
 * önce kontrol edilip ANLAMLI hata mesajına çevrilir.
 *
 * Yalnızca Service'in zorladığı kurallar (veritabanı trigger'i ZORLAMAZ):
 *  - Hiç onaylanmamış (approved_at IS NULL) DISABLED hesap ACTIVE yapılırken işlemi yapan ADMIN
 *    approved_by_id / approved_at olarak yazılır. fn_users_guard yalnızca PENDING -> ACTIVE'i denetler.
 *  - Son aktif ADMIN pasifleştirilemez ve rolü düşürülemez.
 *
 * NOT (kapsam dışı, final): rol/durum değişiklikleri audit_logs'a yazılmalıdır.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final LastAdminGuard lastAdminGuard;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final AuditLogService audit;

    public UserService(UserRepository userRepository, EmployeeRepository employeeRepository,
                       EmployeeService employeeService, LastAdminGuard lastAdminGuard,
                       PasswordEncoder passwordEncoder, Clock clock, AuditLogService audit) {
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.lastAdminGuard = lastAdminGuard;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return userRepository.findAllWithEmployee().stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(Integer userId) {
        return UserResponse.from(load(userId));
    }

    /** Admin'in açtığı hesap: ACTIVE, onaylayan = oluşturan Admin, ilk girişte parola değişimi zorunlu. */
    @Transactional
    public UserResponse create(Integer adminId, UserCreateRequest request) {
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> ApiException.notFound("Çalışan bulunamadı: " + request.employeeId()));
        if (!employee.isActive()) {
            throw ApiException.conflict("Pasif çalışana hesap açılamaz");
        }
        if (userRepository.existsByEmployee_EmployeeId(employee.getEmployeeId())) {
            throw ApiException.conflict("Bu çalışanın zaten bir kullanıcı hesabı var");
        }
        PasswordPolicy.validate(request.temporaryPassword());

        User user = new User();
        user.setEmployee(employee);
        user.setPasswordHash(passwordEncoder.encode(request.temporaryPassword()));
        user.setRole(request.role());
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setMustChangePassword(true);
        user.setApproval(adminId, now());
        userRepository.saveAndFlush(user);
        audit.record(adminId, AuditAction.CREATE, "users", user.getUserId(), null,
                Map.of("employeeId", employee.getEmployeeId(), "role", request.role().name(), "accountStatus", "ACTIVE"));
        return UserResponse.from(user);
    }

    /**
     * Bağlı çalışanın profil alanları (e-posta, departman, aktiflik değişmez).
     * Güncelleme mantığı tek yerdedir: EmployeeService.applyProfile (PUT /api/v1/employees/{id} ile ortak).
     */
    @Transactional
    public UserResponse update(Integer userId, UserUpdateRequest request) {
        User user = load(userId);
        employeeService.applyProfile(user.getEmployee(), request.firstName(), request.lastName(),
                request.phone(), request.jobTitle());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse changeRole(Integer adminId, Integer userId, UserRole newRole) {
        User user = load(userId);
        if (user.getRole() == newRole) {
            return UserResponse.from(user);
        }
        if (user.isActiveAdmin()) {
            lastAdminGuard.ensureAnotherActiveAdmin(user.getUserId());
        }
        UserRole old = user.getRole();
        user.setRole(newRole);
        audit.record(adminId, AuditAction.ROLE_CHANGE, "users", userId, Map.of("role", old.name()), Map.of("role", newRole.name()));
        return UserResponse.from(user);
    }

    /**
     * Durum değişikliği. Başvuru onayı ve reddi de buradan yapılır:
     *   PENDING  -> ACTIVE   : onay (onaylayan = işlemi yapan Admin; kendini onaylayamaz)
     *   PENDING  -> DISABLED : ret (approved_* boş kalır; şemada REJECTED yok)
     *   DISABLED -> ACTIVE   : yeniden aktifleştirme (hiç onaylanmamışsa onaylayan yazılır)
     *   ACTIVE   -> DISABLED : pasifleştirme (son aktif ADMIN için engellenir)
     */
    @Transactional
    public UserResponse changeStatus(Integer adminId, Integer userId, AccountStatus newStatus) {
        if (newStatus == AccountStatus.PENDING) {
            throw ApiException.badRequest("Hesap PENDING durumuna geri alınamaz");
        }
        User user = load(userId);
        if (user.getAccountStatus() == newStatus) {
            return UserResponse.from(user);
        }
        AccountStatus old = user.getAccountStatus();
        if (newStatus == AccountStatus.DISABLED) {
            if (user.isActiveAdmin()) {
                lastAdminGuard.ensureAnotherActiveAdmin(user.getUserId());
            }
            user.setAccountStatus(AccountStatus.DISABLED);
        } else {
            activate(adminId, user);   // PENDING veya DISABLED -> ACTIVE
        }
        audit.record(adminId, AuditAction.STATUS_CHANGE, "users", userId,
                Map.of("accountStatus", old.name()), Map.of("accountStatus", newStatus.name()));
        return UserResponse.from(user);
    }

    /**
     * Hesabı ACTIVE yapar. Hiç onaylanmamış hesapta (approved_at IS NULL) onaylayan olarak işlemi yapan
     * Admin yazılır. PENDING -> ACTIVE'de bunu trigger da zorlar; DISABLED -> ACTIVE'de yalnızca bu metot.
     */
    private void activate(Integer adminId, User user) {
        if (user.getUserId().equals(adminId)) {
            throw ApiException.conflict("Kendi hesabınızı onaylayamaz veya aktifleştiremezsiniz");
        }
        if (!user.getEmployee().isActive()) {
            throw ApiException.conflict("Pasif çalışanın hesabı aktifleştirilemez; önce çalışanı aktifleştirin");
        }
        if (user.getApprovedAt() == null) {
            user.setApproval(adminId, now());
        }
        user.setAccountStatus(AccountStatus.ACTIVE);
    }

    private User load(Integer userId) {
        return userRepository.findByIdWithEmployee(userId)
                .orElseThrow(() -> ApiException.notFound("Kullanıcı bulunamadı: " + userId));
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
