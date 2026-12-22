package com.itops.manager.service;

import com.itops.manager.entity.Department;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Hafta 5: stub (mock + when). Veritabanı yerine depoların cevaplarını biz veririz.
 *
 * Gereksinim: aktif çalışanı olan departman pasife alınamaz.
 *
 *   Kural | Şu anki durum | İşlem     | Aktif çalışan var mı (stub) | Beklenen
 *   K1    | Aktif         | Pasife al | Evet                        | 409 ret, departman aktif kalır
 *   K2    | Aktif         | Pasife al | Hayır                       | Kabul, departman pasif olur
 *   K3    | Pasif         | Aktife al | (sorulmaz)                  | Kabul, departman aktif olur
 */
class DepartmentStatusTest {

    private static final int DEPARTMENT_ID = 1;

    private final DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
    private final EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
    private final DepartmentService service = new DepartmentService(departmentRepository, employeeRepository);

    @Test
    void k1_shouldRejectDeactivationWhenDepartmentHasActiveEmployees() {
        Department department = givenDepartment(true);
        when(employeeRepository.existsByDepartment_DepartmentIdAndActiveTrue(DEPARTMENT_ID)).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> service.changeStatus(DEPARTMENT_ID, false));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertTrue(error.getMessage().contains("Aktif çalışanı olan departman"));
        assertEquals(true, department.isActive());   // reddedilen işlem veriyi değiştirmedi
    }

    @Test
    void k2_shouldDeactivateWhenDepartmentHasNoActiveEmployees() {
        Department department = givenDepartment(true);
        when(employeeRepository.existsByDepartment_DepartmentIdAndActiveTrue(DEPARTMENT_ID)).thenReturn(false);

        service.changeStatus(DEPARTMENT_ID, false);

        assertEquals(false, department.isActive());
    }

    @Test
    void k3_shouldReactivateInactiveDepartment() {
        Department department = givenDepartment(false);

        service.changeStatus(DEPARTMENT_ID, true);

        assertEquals(true, department.isActive());
    }

    /** Stub: departman deposu sorulduğunda bu departmanı döndürür. */
    private Department givenDepartment(boolean active) {
        Department department = new Department();
        ReflectionTestUtils.setField(department, "departmentId", DEPARTMENT_ID);
        department.setName("BT");
        department.setActive(active);
        when(departmentRepository.findById(DEPARTMENT_ID)).thenReturn(Optional.of(department));
        return department;
    }
}
