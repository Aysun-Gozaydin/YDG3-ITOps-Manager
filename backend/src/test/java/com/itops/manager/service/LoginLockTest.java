package com.itops.manager.service;

import com.itops.manager.TestData;
import com.itops.manager.dto.LoginRequest;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.LoginFailedException;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Hafta 4: durum geçiş testi. Hafta 5: sabit saat (Clock.fixed) ve stub.
 *
 * Gereksinim: 5 hatalı girişte hesap 15 dakika kilitlenir. Pasif kullanıcı giremez.
 *
 *   Geçiş | Durum   | Olay [koşul]                    | Yeni durum | Eylem
 *   G1    | AÇIK    | hatalı parola [1-4. deneme]     | AÇIK       | sayaç 1 artar
 *   G2    | AÇIK    | hatalı parola [5. deneme]       | KİLİTLİ    | 15 dakikalık kilit başlar
 *   G3    | AÇIK    | doğru parola                    | AÇIK       | sayaç sıfırlanır
 *   G4    | KİLİTLİ | doğru parola [15 dk dolmadı]    | KİLİTLİ    | giriş reddedilir
 *   G5    | KİLİTLİ | doğru parola [15 dk doldu]      | AÇIK       | giriş kabul edilir
 *   G6    | PASİF   | doğru parola                    | PASİF      | giriş reddedilir (neden: hesap pasif)
 */
class LoginLockTest {

    private static final Instant START = Instant.parse("2026-12-22T10:00:00Z");
    private static final String EMAIL = "user1@itops.local";
    private static final String CORRECT = "Dogru-Parola-1";
    private static final String WRONG = "Yanlis-Parola";

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserRepository userRepository = mock(UserRepository.class);
    private User user;

    @BeforeEach
    void setUp() {
        user = TestData.user(1, UserRole.EMPLOYEE, AccountStatus.ACTIVE, encoder.encode(CORRECT));
        // Stub: veritabanı yerine, sorulduğunda bu kullanıcıyı döndürür.
        when(userRepository.findByEmailWithEmployee(EMAIL)).thenReturn(Optional.of(user));
    }

    @Test
    void g1_shouldStayOpenAfterFourWrongPasswords() {
        failLogin(4);

        assertEquals(4, user.getFailedLoginAttempts());
        assertNull(user.getLockedUntil());
    }

    @Test
    void g2_shouldLockAfterFifthWrongPassword() {
        failLogin(5);

        assertNotNull(user.getLockedUntil());
        assertEquals(START.plus(Duration.ofMinutes(15)), user.getLockedUntil().toInstant());
    }

    @Test
    void g3_shouldResetCounterAfterCorrectPassword() {
        failLogin(4);

        login(CORRECT, START);

        assertEquals(0, user.getFailedLoginAttempts());
    }

    /** Sınır: kilidin bitmesine 1 saniye var, doğru parola bile kabul edilmez. */
    @Test
    void g4_shouldRejectCorrectPasswordOneSecondBeforeLockEnds() {
        failLogin(5);
        Instant oneSecondBefore = START.plus(Duration.ofMinutes(15)).minusSeconds(1);

        LoginFailedException error = assertThrows(LoginFailedException.class,
                () -> login(CORRECT, oneSecondBefore));

        assertEquals(LoginFailedException.Reason.LOCKED, error.getReason());
        assertNotNull(user.getLockedUntil());
    }

    /** Sınır: 15 dakika tam dolduğunda hesap yeniden açılır. */
    @Test
    void g5_shouldAcceptCorrectPasswordWhenLockEnds() {
        failLogin(5);
        Instant lockEnd = START.plus(Duration.ofMinutes(15));

        assertDoesNotThrow(() -> login(CORRECT, lockEnd));

        assertNull(user.getLockedUntil());
        assertEquals(0, user.getFailedLoginAttempts());
    }

    /** Parola doğru ve kilit yok; ret nedeni yalnızca hesabın pasif olmasıdır. */
    @Test
    void g6_shouldRejectCorrectPasswordWhenAccountIsDisabled() {
        user.setAccountStatus(AccountStatus.DISABLED);

        LoginFailedException error = assertThrows(LoginFailedException.class, () -> login(CORRECT, START));

        assertEquals(LoginFailedException.Reason.ACCOUNT_DISABLED, error.getReason());
        assertEquals(AccountStatus.DISABLED, user.getAccountStatus());
        assertNull(user.getLockedUntil());
        assertEquals(0, user.getFailedLoginAttempts());
    }

    /** Başlangıç anında verilen sayıda hatalı giriş yapar. */
    private void failLogin(int times) {
        for (int i = 0; i < times; i++) {
            assertThrows(LoginFailedException.class, () -> login(WRONG, START));
        }
    }

    /** Saati verilen ana sabitleyip giriş yapar; testte 15 dakika beklemek gerekmez. */
    private void login(String password, Instant now) {
        AuthService service = new AuthService(userRepository, mock(EmployeeRepository.class), encoder,
                mock(JwtService.class), Clock.fixed(now, ZoneOffset.UTC), 5, Duration.ofMinutes(15),
                mock(AuditLogService.class));

        service.login(new LoginRequest(EMAIL, password));
    }
}
