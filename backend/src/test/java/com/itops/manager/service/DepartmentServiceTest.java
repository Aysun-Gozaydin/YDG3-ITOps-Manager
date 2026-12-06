package com.itops.manager.service;

import com.itops.manager.dto.DepartmentRequest;
import com.itops.manager.entity.Department;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    @Mock DepartmentRepository departmentRepository;
    @Mock EmployeeRepository employeeRepository;

    private DepartmentService service;

    @BeforeEach
    void setUp() {
        service = new DepartmentService(departmentRepository, employeeRepository);
    }

    static Department department(int id, String name, boolean active) {
        Department d = new Department();
        ReflectionTestUtils.setField(d, "departmentId", id);
        d.setName(name);
        d.setActive(active);
        return d;
    }

    private Department given(Department d) {
        when(departmentRepository.findById(d.getDepartmentId())).thenReturn(Optional.of(d));
        return d;
    }

    private static void assertApi(Runnable call, HttpStatus status, String messagePart) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                .hasMessageContaining(messagePart)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(status));
    }

    @Test
    void createTrimsNameAndBlankDescriptionBecomesNull() {
        when(departmentRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        var response = service.create(new DepartmentRequest("  Muhasebe ", "   "));
        assertThat(response.name()).isEqualTo("Muhasebe");
        assertThat(response.description()).isNull();
        assertThat(response.active()).isTrue();
    }

    @Test
    void createRejectsDuplicateName() {
        when(departmentRepository.existsByName("Muhasebe")).thenReturn(true);
        assertApi(() -> service.create(new DepartmentRequest("Muhasebe", null)), HttpStatus.CONFLICT, "zaten var");
        verify(departmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsNameOfAnotherDepartmentButAllowsOwnName() {
        Department d = given(department(1, "BT", true));
        when(departmentRepository.existsByNameAndDepartmentIdNot("İK", 1)).thenReturn(true);
        assertApi(() -> service.update(1, new DepartmentRequest("İK", null)), HttpStatus.CONFLICT, "zaten var");
        assertThat(d.getName()).isEqualTo("BT");

        service.update(1, new DepartmentRequest("BT", "Bilgi Teknolojileri"));
        assertThat(d.getDescription()).isEqualTo("Bilgi Teknolojileri");
    }

    @Test
    void cannotDeactivateDepartmentWithActiveEmployees() {
        Department d = given(department(1, "BT", true));
        when(employeeRepository.existsByDepartment_DepartmentIdAndActiveTrue(1)).thenReturn(true);
        assertApi(() -> service.changeStatus(1, false), HttpStatus.CONFLICT, "Aktif çalışanı olan departman");
        assertThat(d.isActive()).isTrue();
    }

    @Test
    void deactivateAndReactivateEmptyDepartment() {
        Department d = given(department(1, "BT", true));
        service.changeStatus(1, false);
        assertThat(d.isActive()).isFalse();
        service.changeStatus(1, true);
        assertThat(d.isActive()).isTrue();
    }

    @Test
    void loadActiveRejectsMissingAndInactiveDepartment() {
        when(departmentRepository.findById(9)).thenReturn(Optional.empty());
        assertApi(() -> service.loadActive(9), HttpStatus.BAD_REQUEST, "Departman bulunamadı");
        given(department(2, "Eski", false));
        assertApi(() -> service.loadActive(2), HttpStatus.CONFLICT, "Pasif departmana");
    }

    @Test
    void unknownDepartmentIs404() {
        when(departmentRepository.findById(99)).thenReturn(Optional.empty());
        assertApi(() -> service.get(99), HttpStatus.NOT_FOUND, "Departman bulunamadı");
    }
}
