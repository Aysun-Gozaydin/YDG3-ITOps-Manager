package com.itops.manager.service;

import com.itops.manager.TestData;
import com.itops.manager.dto.EmployeeCreateRequest;
import com.itops.manager.dto.EmployeeUpdateRequest;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.Department;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    private static final LocalDate HIRE = LocalDate.of(2024, 1, 15);

    @Mock EmployeeRepository employeeRepository;
    @Mock UserRepository userRepository;
    @Mock DepartmentService departmentService;

    private EmployeeService service;
    private Department it;

    @BeforeEach
    void setUp() {
        service = new EmployeeService(employeeRepository, userRepository, departmentService, new LastAdminGuard(userRepository));
        it = DepartmentServiceTest.department(1, "BT", true);
    }

    private Employee given(int id, boolean active) {
        Employee e = TestData.employee(id, "e" + id + "@itops.local", active);
        e.setDepartment(it);
        when(employeeRepository.findByIdWithDepartment(id)).thenReturn(Optional.of(e));
        return e;
    }

    private static AuthenticatedUser caller(int userId, UserRole role) {
        return new AuthenticatedUser(userId, "x@itops.local", role, false, true, true);
    }

    private static void assertApi(Runnable call, HttpStatus status, String messagePart) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                .hasMessageContaining(messagePart)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(status));
    }

    // ------------------------------------------------------------------ oluşturma

    @Test
    void createLowercasesEmailWithRootLocaleAndTrimsFields() {
        when(departmentService.loadActive(1)).thenReturn(it);
        when(employeeRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create(new EmployeeCreateRequest(1, " Işıl ", "Kaya", " INFO.Isil@ITOPS.local ",
                "", "Uzman", HIRE));

        // Locale.ROOT: "I" -> "i" (Turkce locale'de "ı" olurdu ve CHECK/eşleşme bozulurdu)
        assertThat(response.email()).isEqualTo("info.isil@itops.local");
        assertThat(response.firstName()).isEqualTo("Işıl");
        assertThat(response.phone()).isNull();
        assertThat(response.departmentName()).isEqualTo("BT");
        assertThat(response.active()).isTrue();
    }

    @Test
    void createRejectsDuplicateEmailAfterNormalizing() {
        when(departmentService.loadActive(1)).thenReturn(it);
        when(employeeRepository.existsByEmail("ali@itops.local")).thenReturn(true);
        assertApi(() -> service.create(new EmployeeCreateRequest(1, "Ali", "Can", "ALI@itops.local", null, null, HIRE)),
                HttpStatus.CONFLICT, "e-posta");
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    // ------------------------------------------------------------------ güncelleme

    @Test
    void updateChangesProfileAndDepartmentButNeverEmail() {
        Employee e = given(5, true);
        Department hr = DepartmentServiceTest.department(2, "İK", true);
        when(departmentService.loadActive(2)).thenReturn(hr);

        service.update(5, new EmployeeUpdateRequest(2, "Yeni", "Ad", " ", " Analist ", HIRE));

        assertThat(e.getDepartment()).isSameAs(hr);
        assertThat(e.getFirstName()).isEqualTo("Yeni");
        assertThat(e.getPhone()).isNull();
        assertThat(e.getJobTitle()).isEqualTo("Analist");
        assertThat(e.getHireDate()).isEqualTo(HIRE);
        assertThat(e.getEmail()).isEqualTo("e5@itops.local");
    }

    @Test
    void updateKeepingSameDepartmentDoesNotRequireItToBeActive() {
        it.setActive(false);   // pasif çalışan pasif departmanda kalabilir
        Employee e = given(5, false);
        service.update(5, new EmployeeUpdateRequest(1, "A", "B", null, null, HIRE));
        verify(departmentService, never()).loadActive(any());
        assertThat(e.getFirstName()).isEqualTo("A");
    }

    // ------------------------------------------------------------------ görünürlük

    @Test
    void employeeCanReadOnlyOwnRecord() {
        given(5, true);
        when(userRepository.findEmployeeIdByUserId(50)).thenReturn(Optional.of(5));
        assertThat(service.get(caller(50, UserRole.EMPLOYEE), 5).employeeId()).isEqualTo(5);

        assertApi(() -> service.get(caller(50, UserRole.EMPLOYEE), 6), HttpStatus.FORBIDDEN, "kendi çalışan kaydınızı");
        verify(employeeRepository, never()).findByIdWithDepartment(6);   // başkasının kaydı hiç okunmaz
    }

    @Test
    void itStaffCanReadAnyRecord() {
        given(6, true);
        assertThat(service.get(caller(60, UserRole.IT_STAFF), 6).employeeId()).isEqualTo(6);
        verify(userRepository, never()).findEmployeeIdByUserId(any());
    }

    @Test
    void listPassesFiltersToRepository() {
        when(employeeRepository.search(1, true)).thenReturn(List.of());
        assertThat(service.list(1, true)).isEmpty();
        verify(employeeRepository).search(1, true);
    }

    // ------------------------------------------------------------------ aktiflik

    @Test
    void cannotDeactivateEmployeeWithActiveAssignment() {
        Employee e = given(5, true);
        when(employeeRepository.hasActiveAssignment(5)).thenReturn(true);
        assertApi(() -> service.changeStatus(5, false), HttpStatus.CONFLICT, "Zimmetli cihazı olan çalışan");
        assertThat(e.isActive()).isTrue();
        verify(employeeRepository, never()).flush();
    }

    @Test
    void cannotDeactivateEmployeeOfLastActiveAdmin() {
        Employee e = given(5, true);
        User admin = TestData.user(1, UserRole.ADMIN, AccountStatus.ACTIVE, "h");
        admin.setEmployee(e);
        when(userRepository.findByEmployee_EmployeeId(5)).thenReturn(Optional.of(admin));
        when(userRepository.lockUsersByRoleAndStatus(UserRole.ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(admin));

        assertApi(() -> service.changeStatus(5, false), HttpStatus.CONFLICT, "son aktif ADMIN");
        assertThat(e.isActive()).isTrue();
    }

    @Test
    void deactivateEmployeeFlushesSoTriggerRuns() {
        Employee e = given(5, true);
        service.changeStatus(5, false);
        assertThat(e.isActive()).isFalse();
        verify(employeeRepository).flush();   // hesabı DISABLED yapmak trigger'in işi; Java tekrarlamaz
        verify(userRepository, never()).save(any());
    }

    @Test
    void cannotReactivateEmployeeInInactiveDepartment() {
        it.setActive(false);
        given(5, false);
        assertApi(() -> service.changeStatus(5, true), HttpStatus.CONFLICT, "Pasif departmandaki");
    }

    @Test
    void unknownEmployeeIs404() {
        when(employeeRepository.findByIdWithDepartment(99)).thenReturn(Optional.empty());
        assertApi(() -> service.changeStatus(99, false), HttpStatus.NOT_FOUND, "Çalışan bulunamadı");
    }
}
