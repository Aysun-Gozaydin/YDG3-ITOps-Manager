package com.itops.manager.service;

import com.itops.manager.TestData;
import com.itops.manager.dto.ChangePasswordRequest;
import com.itops.manager.dto.LoginRequest;
import com.itops.manager.dto.LoginResponse;
import com.itops.manager.dto.RegisterRequest;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.exception.LoginFailedException;
import com.itops.manager.exception.LoginFailedException.Reason;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-15T10:00:00Z");
    private static final OffsetDateTime NOW = OffsetDateTime.ofInstant(T0, ZoneOffset.UTC);
    private static final String EMAIL = "user1@itops.local";
    private static final String PASSWORD = "Dogru-Parola-1";

    // Hizli olsun diye düşük maliyetli gerçek BCrypt (testte hash'in gerçekten doğrulanması için)
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final String hash = encoder.encode(PASSWORD);

    @Mock UserRepository userRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock JwtService jwtService;

    private AuthService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = authServiceAt(T0);
        user = TestData.user(1, UserRole.EMPLOYEE, AccountStatus.ACTIVE, hash);
    }

    private AuthService authServiceAt(Instant now) {
        return new AuthService(userRepository, employeeRepository, encoder, jwtService,
                Clock.fixed(now, ZoneOffset.UTC), 5, Duration.ofMinutes(15),
                org.mockito.Mockito.mock(AuditLogService.class));
    }

    private Reason loginFailureReason(String password) {
        try {
            service.login(new LoginRequest(EMAIL, password));
        } catch (LoginFailedException e) {
            assertThat(e.getMessage()).isEqualTo(LoginFailedException.PUBLIC_MESSAGE);
            return e.getReason();
        }
        throw new AssertionError("Giris basarisiz olmaliydi");
    }

    // ------------------------------------------------------------------ login

    @Test
    void successfulLoginResetsCounterAndSetsLastLogin() {
        user.setFailedLoginAttempts(3);
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(1)).thenReturn("token");
        when(jwtService.getExpirationSeconds()).thenReturn(1800L);

        LoginResponse response = service.login(new LoginRequest(EMAIL, PASSWORD));

        assertThat(response.accessToken()).isEqualTo("token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.role()).isEqualTo(UserRole.EMPLOYEE);
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
    }

    @Test
    void emailIsNormalizedWithRootLocaleEvenUnderTurkishDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
            when(jwtService.generateToken(1)).thenReturn("token");
            // Turkce locale'de "I".toLowerCase() = "ı" olurdu; "USER1@ITOPS.LOCAL" eşleşmezdi.
            service.login(new LoginRequest("  USER1@ITOPS.LOCAL ", PASSWORD));
            verify(userRepository).findByEmailWithEmployee(EMAIL);
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void unknownEmailFailsWithGenericMessage() {
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.empty());
        assertThat(loginFailureReason(PASSWORD)).isEqualTo(Reason.UNKNOWN_EMAIL);
    }

    @Test
    void wrongPasswordIncrementsCounterWithoutLocking() {
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        assertThat(loginFailureReason("yanlis-parola")).isEqualTo(Reason.BAD_PASSWORD);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void fifthWrongPasswordLocksFor15Minutes() {
        user.setFailedLoginAttempts(4);
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        assertThat(loginFailureReason("yanlis-parola")).isEqualTo(Reason.BAD_PASSWORD);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.getLockedUntil()).isEqualTo(NOW.plusMinutes(15));
    }

    @Test
    void lockedAccountRejectsEvenCorrectPassword() {
        user.setFailedLoginAttempts(5);
        user.setLockedUntil(NOW.plusMinutes(1));
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        assertThat(loginFailureReason(PASSWORD)).isEqualTo(Reason.LOCKED);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void expiredLockIsLiftedAutomatically() {
        user.setFailedLoginAttempts(5);
        user.setLockedUntil(NOW.minusSeconds(1));
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(1)).thenReturn("token");

        service.login(new LoginRequest(EMAIL, PASSWORD));

        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void wrongPasswordAfterExpiredLockStartsCountingFromOne() {
        user.setFailedLoginAttempts(5);
        user.setLockedUntil(NOW.minusSeconds(1));
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
        assertThat(loginFailureReason("yanlis")).isEqualTo(Reason.BAD_PASSWORD);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void pendingDisabledAndInactiveEmployeeCannotLogIn() {
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));

        user.setAccountStatus(AccountStatus.PENDING);
        assertThat(loginFailureReason(PASSWORD)).isEqualTo(Reason.ACCOUNT_PENDING);

        user.setAccountStatus(AccountStatus.DISABLED);
        assertThat(loginFailureReason(PASSWORD)).isEqualTo(Reason.ACCOUNT_DISABLED);

        user.setAccountStatus(AccountStatus.ACTIVE);
        user.getEmployee().setActive(false);
        assertThat(loginFailureReason(PASSWORD)).isEqualTo(Reason.EMPLOYEE_INACTIVE);

        verify(jwtService, never()).generateToken(any());
    }

    // ------------------------------------------------------------------ register

    @Test
    void registerCreatesPendingEmployeeAccountWithBcryptHash() {
        Employee employee = TestData.employee(7, "yeni@itops.local", true);
        when(employeeRepository.findByEmail("yeni@itops.local")).thenReturn(Optional.of(employee));
        when(userRepository.existsByEmployee_EmployeeId(7)).thenReturn(false);

        service.register(new RegisterRequest("Yeni@ITOPS.local", "Basvuru-Parola-1"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getAccountStatus()).isEqualTo(AccountStatus.PENDING);
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.EMPLOYEE);
        assertThat(saved.getValue().getApprovedById()).isNull();
        assertThat(saved.getValue().getPasswordHash()).matches("^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$");
        assertThat(encoder.matches("Basvuru-Parola-1", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void registerSilentlyIgnoresUnknownInactiveOrExistingEmployee() {
        when(employeeRepository.findByEmail("yok@itops.local")).thenReturn(Optional.empty());
        service.register(new RegisterRequest("yok@itops.local", "Basvuru-Parola-1"));

        when(employeeRepository.findByEmail("pasif@itops.local"))
                .thenReturn(Optional.of(TestData.employee(8, "pasif@itops.local", false)));
        service.register(new RegisterRequest("pasif@itops.local", "Basvuru-Parola-1"));

        when(employeeRepository.findByEmail("var@itops.local"))
                .thenReturn(Optional.of(TestData.employee(9, "var@itops.local", true)));
        when(userRepository.existsByEmployee_EmployeeId(9)).thenReturn(true);
        service.register(new RegisterRequest("var@itops.local", "Basvuru-Parola-1"));

        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsTooShortOrTooLongPassword() {
        assertThatThrownBy(() -> service.register(new RegisterRequest("a@itops.local", "kisa")))
                .isInstanceOf(ApiException.class).hasMessageContaining("en az 8");
        // 40 x "ş" = 80 bayt (> 72), karakter sayısı 40 olmasına rağmen reddedilir
        assertThatThrownBy(() -> service.register(new RegisterRequest("a@itops.local", "ş".repeat(40))))
                .isInstanceOf(ApiException.class).hasMessageContaining("72 bayt");
        verify(userRepository, never()).save(any());
    }

    // ------------------------------------------------------------------ profile

    @Test
    void updateMyProfileChangesOnlyPhone() {
        user.getEmployee().setJobTitle("Muhasebeci");
        when(userRepository.findByIdWithEmployee(1)).thenReturn(Optional.of(user));

        var response = service.updateMyProfile(1, new com.itops.manager.dto.ProfileUpdateRequest(" 0532 111 22 33 "));

        assertThat(user.getEmployee().getPhone()).isEqualTo("0532 111 22 33");
        assertThat(user.getEmployee().getJobTitle()).isEqualTo("Muhasebeci");
        assertThat(response.phone()).isEqualTo("0532 111 22 33");
    }

    // ------------------------------------------------------------------ change password

    @Test
    void changePasswordClearsMustChangeFlag() {
        user.setMustChangePassword(true);
        when(userRepository.findByIdWithEmployee(1)).thenReturn(Optional.of(user));

        service.changePassword(1, new ChangePasswordRequest(PASSWORD, "Yeni-Parola-123"));

        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(encoder.matches("Yeni-Parola-123", user.getPasswordHash())).isTrue();
    }

    @Test
    void changePasswordRequiresCorrectCurrentAndDifferentNewPassword() {
        when(userRepository.findByIdWithEmployee(1)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.changePassword(1, new ChangePasswordRequest("yanlis", "Yeni-Parola-123")))
                .isInstanceOf(ApiException.class).hasMessageContaining("Mevcut parola hatalı");
        assertThatThrownBy(() -> service.changePassword(1, new ChangePasswordRequest(PASSWORD, PASSWORD)))
                .isInstanceOf(ApiException.class).hasMessageContaining("aynı olamaz");
        assertThat(user.getPasswordHash()).isEqualTo(hash);
    }
}
