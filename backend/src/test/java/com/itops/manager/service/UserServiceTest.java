package com.itops.manager.service;

import com.itops.manager.TestData;
import com.itops.manager.dto.UserCreateRequest;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-15T10:00:00Z");
    private static final OffsetDateTime NOW = OffsetDateTime.ofInstant(T0, ZoneOffset.UTC);
    private static final String HASH = new BCryptPasswordEncoder(4).encode("irrelevant-pw");
    private static final int ADMIN_ID = 1;

    @Mock UserRepository userRepository;
    @Mock EmployeeRepository employeeRepository;

    private UserService service;
    private User admin;

    @BeforeEach
    void setUp() {
        // EmployeeService gerçek (profil güncellemesinin tek yeri applyProfile); bağımlılıkları burada kullanılmaz.
        EmployeeService employeeService = new EmployeeService(employeeRepository, userRepository, null, null);
        service = new UserService(userRepository, employeeRepository, employeeService, new LastAdminGuard(userRepository),
                new BCryptPasswordEncoder(4), Clock.fixed(T0, ZoneOffset.UTC), org.mockito.Mockito.mock(AuditLogService.class));
        admin = TestData.user(ADMIN_ID, UserRole.ADMIN, AccountStatus.ACTIVE, HASH);
    }

    private User given(User user) {
        when(userRepository.findByIdWithEmployee(user.getUserId())).thenReturn(Optional.of(user));
        return user;
    }

    private static void assertApi(Runnable call, HttpStatus status, String messagePart) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                .hasMessageContaining(messagePart)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(status));
    }

    // ------------------------------------------------------------------ approve / reject

    @Test
    void approveSetsActiveAndApprover() {
        User pending = given(TestData.user(2, UserRole.EMPLOYEE, AccountStatus.PENDING, HASH));
        service.changeStatus(ADMIN_ID, 2, AccountStatus.ACTIVE);
        assertThat(pending.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(pending.getApprovedById()).isEqualTo(ADMIN_ID);
        assertThat(pending.getApprovedAt()).isEqualTo(NOW);
    }

    @Test
    void approveRejectsSelfAndInactiveEmployee() {
        User self = given(TestData.user(3, UserRole.ADMIN, AccountStatus.PENDING, HASH));
        assertApi(() -> service.changeStatus(3, 3, AccountStatus.ACTIVE), HttpStatus.CONFLICT, "Kendi hesabınızı");
        assertThat(self.getAccountStatus()).isEqualTo(AccountStatus.PENDING);

        User inactive = given(TestData.user(4, UserRole.EMPLOYEE, AccountStatus.PENDING, HASH));
        inactive.getEmployee().setActive(false);
        assertApi(() -> service.changeStatus(ADMIN_ID, 4, AccountStatus.ACTIVE), HttpStatus.CONFLICT, "Pasif çalışan");
    }

    @Test
    void rejectMakesPendingDisabledWithoutApprover() {
        User pending = given(TestData.user(2, UserRole.EMPLOYEE, AccountStatus.PENDING, HASH));
        service.changeStatus(ADMIN_ID, 2, AccountStatus.DISABLED);
        assertThat(pending.getAccountStatus()).isEqualTo(AccountStatus.DISABLED);
        assertThat(pending.getApprovedById()).isNull();
        assertThat(pending.getApprovedAt()).isNull();
    }

    // ------------------------------------------------------------------ status

    @Test
    void activatingNeverApprovedDisabledAccountRecordsApprover() {
        // Reddedilmiş başvuru: DISABLED, approved_at NULL. Trigger bu geçişi denetlemez; Service denetler.
        User rejected = given(TestData.user(2, UserRole.EMPLOYEE, AccountStatus.DISABLED, HASH));
        service.changeStatus(ADMIN_ID, 2, AccountStatus.ACTIVE);
        assertThat(rejected.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(rejected.getApprovedById()).isEqualTo(ADMIN_ID);
        assertThat(rejected.getApprovedAt()).isEqualTo(NOW);
    }

    @Test
    void reactivatingPreviouslyApprovedAccountKeepsOriginalApprover() {
        User user = given(TestData.user(2, UserRole.EMPLOYEE, AccountStatus.DISABLED, HASH));
        OffsetDateTime originalApproval = NOW.minusDays(100);
        user.setApproval(9, originalApproval);
        service.changeStatus(ADMIN_ID, 2, AccountStatus.ACTIVE);
        assertThat(user.getApprovedById()).isEqualTo(9);
        assertThat(user.getApprovedAt()).isEqualTo(originalApproval);
    }

    @Test
    void statusCannotBeSetBackToPending() {
        assertApi(() -> service.changeStatus(ADMIN_ID, 2, AccountStatus.PENDING), HttpStatus.BAD_REQUEST, "PENDING");
    }

    // ------------------------------------------------------------------ last admin

    @Test
    void lastActiveAdminCannotDisableHimselfOrDemote() {
        given(admin);
        when(userRepository.lockUsersByRoleAndStatus(UserRole.ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(admin));

        assertApi(() -> service.changeStatus(ADMIN_ID, ADMIN_ID, AccountStatus.DISABLED), HttpStatus.CONFLICT, "son aktif ADMIN");
        assertApi(() -> service.changeRole(ADMIN_ID, ADMIN_ID, UserRole.IT_STAFF), HttpStatus.CONFLICT, "son aktif ADMIN");
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void adminCanBeDisabledWhenAnotherActiveAdminExists() {
        User otherAdmin = TestData.user(5, UserRole.ADMIN, AccountStatus.ACTIVE, HASH);
        given(admin);
        when(userRepository.lockUsersByRoleAndStatus(UserRole.ADMIN, AccountStatus.ACTIVE))
                .thenReturn(List.of(admin, otherAdmin));

        service.changeStatus(ADMIN_ID, ADMIN_ID, AccountStatus.DISABLED);
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.DISABLED);
    }

    @Test
    void changingNonAdminDoesNotCheckAdminCount() {
        User it = given(TestData.user(2, UserRole.IT_STAFF, AccountStatus.ACTIVE, HASH));
        service.changeRole(ADMIN_ID, 2, UserRole.EMPLOYEE);
        assertThat(it.getRole()).isEqualTo(UserRole.EMPLOYEE);
        verify(userRepository, never()).lockUsersByRoleAndStatus(any(), any());
    }

    // ------------------------------------------------------------------ create

    @Test
    void adminCreatedUserIsActiveApprovedByAdminAndMustChangePassword() {
        Employee employee = TestData.employee(20, "yeni@itops.local", true);
        when(employeeRepository.findById(20)).thenReturn(Optional.of(employee));
        when(userRepository.existsByEmployee_EmployeeId(20)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create(ADMIN_ID, new UserCreateRequest(20, UserRole.IT_STAFF, "Gecici-Parola-1"));

        assertThat(response.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.role()).isEqualTo(UserRole.IT_STAFF);
        assertThat(response.mustChangePassword()).isTrue();
        assertThat(response.approvedById()).isEqualTo(ADMIN_ID);
        assertThat(response.approvedAt()).isEqualTo(NOW);
    }

    @Test
    void createRejectsMissingInactiveOrAlreadyLinkedEmployee() {
        when(employeeRepository.findById(20)).thenReturn(Optional.empty());
        assertApi(() -> service.create(ADMIN_ID, new UserCreateRequest(20, UserRole.EMPLOYEE, "Gecici-Parola-1")),
                HttpStatus.NOT_FOUND, "Çalışan bulunamadı");

        when(employeeRepository.findById(21)).thenReturn(Optional.of(TestData.employee(21, "p@itops.local", false)));
        assertApi(() -> service.create(ADMIN_ID, new UserCreateRequest(21, UserRole.EMPLOYEE, "Gecici-Parola-1")),
                HttpStatus.CONFLICT, "Pasif çalışana");

        when(employeeRepository.findById(22)).thenReturn(Optional.of(TestData.employee(22, "v@itops.local", true)));
        when(userRepository.existsByEmployee_EmployeeId(22)).thenReturn(true);
        assertApi(() -> service.create(ADMIN_ID, new UserCreateRequest(22, UserRole.EMPLOYEE, "Gecici-Parola-1")),
                HttpStatus.CONFLICT, "zaten bir kullanıcı");

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateChangesLinkedEmployeeProfileButNotEmail() {
        User user = given(TestData.user(2, UserRole.EMPLOYEE, AccountStatus.ACTIVE, HASH));
        String email = user.getEmployee().getEmail();

        var response = service.update(2, new com.itops.manager.dto.UserUpdateRequest(
                "  Yeni Ad ", "Yeni Soyad", "  ", "Uzman"));

        assertThat(user.getEmployee().getFirstName()).isEqualTo("Yeni Ad");
        assertThat(user.getEmployee().getLastName()).isEqualTo("Yeni Soyad");
        assertThat(user.getEmployee().getPhone()).isNull();          // boş telefon -> NULL
        assertThat(user.getEmployee().getJobTitle()).isEqualTo("Uzman");
        assertThat(user.getEmployee().getEmail()).isEqualTo(email);
        assertThat(response.firstName()).isEqualTo("Yeni Ad");
    }

    @Test
    void unknownUserIs404() {
        when(userRepository.findByIdWithEmployee(99)).thenReturn(Optional.empty());
        assertApi(() -> service.get(99), HttpStatus.NOT_FOUND, "Kullanıcı bulunamadı");
    }
}
