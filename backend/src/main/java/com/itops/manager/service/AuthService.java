package com.itops.manager.service;

import com.itops.manager.dto.ChangePasswordRequest;
import com.itops.manager.dto.LoginRequest;
import com.itops.manager.dto.LoginResponse;
import com.itops.manager.dto.ProfileUpdateRequest;
import com.itops.manager.dto.RegisterRequest;
import com.itops.manager.dto.UserResponse;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.exception.LoginFailedException;
import com.itops.manager.exception.LoginFailedException.Reason;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Giriş, kayıt (başvuru), profil ve parola değiştirme.
 *
 * NOT (kapsam dışı, final): login / logout / rol değişikliği audit_logs'a yazılmalıdır.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;
    private final int maxFailedAttempts;
    private final Duration lockDuration;
    // Bilinmeyen e-postada da bir bcrypt karşılaştırması yapılır; yanıt süresi kullanıcının
    // var olup olmadığını ele vermesin diye.
    private final String dummyHash;
    private final AuditLogService audit;

    public AuthService(UserRepository userRepository,
                       EmployeeRepository employeeRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       Clock clock,
                       @Value("${app.security.login.max-failed-attempts}") int maxFailedAttempts,
                       @Value("${app.security.login.lock-duration}") Duration lockDuration,
                       AuditLogService audit) {
        if (maxFailedAttempts < 1) {
            throw new IllegalStateException("app.security.login.max-failed-attempts en az 1 olmalidir");
        }
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockDuration = lockDuration;
        this.audit = audit;
        this.dummyHash = passwordEncoder.encode("timing-equalizer-not-a-real-password");
    }

    /**
     * Başarısız denemede sayaç/kilit değişikliği kalıcı olmalı; bu yüzden LoginFailedException
     * transaction'i geri ALDIRMAZ (noRollbackFor).
     */
    @Transactional(noRollbackFor = LoginFailedException.class)
    public LoginResponse login(LoginRequest request) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<User> found = userRepository.findByEmailWithEmployee(EmailNormalizer.normalize(request.email()));
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw fail(null, request.email(), Reason.UNKNOWN_EMAIL);
        }
        User user = found.get();

        if (user.getLockedUntil() != null) {
            if (user.isLockedAt(now)) {
                throw fail(user, null, Reason.LOCKED);
            }
            // Kilit süresi dolmuş: kendiliğinden açılır, sayaç sıfırdan başlar.
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= maxFailedAttempts) {
                user.setLockedUntil(now.plus(lockDuration));
            }
            throw fail(user, null, Reason.BAD_PASSWORD);
        }

        if (user.getAccountStatus() == AccountStatus.PENDING) {
            throw fail(user, null, Reason.ACCOUNT_PENDING);
        }
        if (user.getAccountStatus() == AccountStatus.DISABLED) {
            throw fail(user, null, Reason.ACCOUNT_DISABLED);
        }
        if (!user.getEmployee().isActive()) {
            throw fail(user, null, Reason.EMPLOYEE_INACTIVE);
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        audit.record(user.getUserId(), AuditAction.LOGIN_SUCCESS, "users", user.getUserId(), null, null);
        return new LoginResponse(jwtService.generateToken(user.getUserId()), "Bearer",
                jwtService.getExpirationSeconds(), user.getRole(), user.isMustChangePassword());
    }

    /**
     * Başarısız giriş denetim kaydı. login() transaction'i LoginFailedException'da geri alınmadığı için
     * (noRollbackFor) kayıt kalıcıdır. Parola hiçbir zaman yazılmaz; bilinmeyen e-posta yalnızca küçültülmüş haliyle.
     */
    private LoginFailedException fail(User user, String email, Reason reason) {
        java.util.Map<String, Object> v = new java.util.LinkedHashMap<>();
        v.put("reason", reason.name());
        if (user == null && email != null) {
            v.put("email", EmailNormalizer.normalize(email));
        }
        audit.record(user == null ? null : user.getUserId(), AuditAction.LOGIN_FAILED, "users",
                user == null ? null : user.getUserId(), null, v);
        return new LoginFailedException(reason);
    }

    /**
     * Çalışan başvurusu. Basarili olsun olmasın çağıran HER ZAMAN aynı cevabı alır (controller 202 döner):
     * çalışan yoksa, pasifse veya zaten hesabı varsa hiçbir şey yazılmaz.
     * Hesap EMPLOYEE rolünde ve PENDING olarak açılır; Admin onaylamadan giriş yapılamaz.
     *
     * Bilerek @Transactional DEGIL: e-zamanlı iki başvuruda UNIQUE(employee_id) ihlali save()'in kendi
     * transaction'inda oluşur ve burada yutulabilir (aksi halde dış transaction rollback-only kalırdı).
     */
    public void register(RegisterRequest request) {
        PasswordPolicy.validate(request.password());
        // Hash her durumda hesaplanır: yanıt süresi e-postanın kayıtlı olup olmadığını ele vermesin.
        String hash = passwordEncoder.encode(request.password());

        Optional<Employee> employee = employeeRepository.findByEmail(EmailNormalizer.normalize(request.email()));
        if (employee.isEmpty() || !employee.get().isActive()
                || userRepository.existsByEmployee_EmployeeId(employee.get().getEmployeeId())) {
            return;
        }
        User user = new User();
        user.setEmployee(employee.get());
        user.setPasswordHash(hash);
        user.setRole(UserRole.EMPLOYEE);
        user.setAccountStatus(AccountStatus.PENDING);
        user.setMustChangePassword(false);
        try {
            userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // Aynı çalışan için es zamanlı ikinci başvuru: sessizce yok sayılır.
        }
    }

    @Transactional(readOnly = true)
    public UserResponse me(Integer userId) {
        return UserResponse.from(loadUser(userId));
    }

    /** Kullanıcının kendi profili: yalnızca telefon (bkz. ProfileUpdateRequest). */
    @Transactional
    public UserResponse updateMyProfile(Integer userId, ProfileUpdateRequest request) {
        User user = loadUser(userId);
        user.getEmployee().setPhone(UserService.blankToNull(request.phone()));
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Integer userId, ChangePasswordRequest request) {
        User user = loadUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Mevcut parola hatalı");
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw ApiException.badRequest("Yeni parola mevcut parolayla aynı olamaz");
        }
        PasswordPolicy.validate(request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
    }

    private User loadUser(Integer userId) {
        // Filtre kullanıcıyı az önce doğruladı; burada bulunamaması beklenmez.
        return userRepository.findByIdWithEmployee(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Kullanıcı bulunamadı"));
    }
}
