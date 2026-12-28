package com.itops.manager.service;

import com.itops.manager.dto.DepartmentRequest;
import com.itops.manager.dto.DepartmentResponse;
import com.itops.manager.entity.Department;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.EmployeeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Departman yönetimi. Okuma: tüm roller. Değiştirme: yalnızca ADMIN (SecurityConfig).
 * Fiziksel silme yoktur; pasifleştirme (is_active = false) vardır.
 *
 * Veritabanı zaten zorlar: ad boş olamaz (ck_departments_not_blank), ad tekil (uq_departments_name).
 * Ad tekilliği burada önce kontrol edilir; yarış durumunda DB hatası GlobalExceptionHandler'da
 * aynı anlamlı mesaja çevrilir.
 *
 * Yalnızca Service'in zorladığı kural: aktif çalışanı olan departman pasife alınamaz.
 */
@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;

    public DepartmentService(DepartmentRepository departmentRepository, EmployeeRepository employeeRepository) {
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
    }

    /** active = null ise hepsi. */
    @Transactional(readOnly = true)
    public List<DepartmentResponse> list(Boolean active) {
        List<Department> list = active == null
                ? departmentRepository.findAllByOrderByNameAsc()
                : departmentRepository.findByActiveOrderByNameAsc(active);
        return list.stream().map(DepartmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public DepartmentResponse get(Integer departmentId) {
        return DepartmentResponse.from(load(departmentId));
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        String name = request.name().trim();
        if (departmentRepository.existsByName(name)) {
            throw ApiException.conflict(DUPLICATE_NAME);
        }
        Department department = new Department();
        department.setName(name);
        department.setDescription(UserService.blankToNull(request.description()));
        return DepartmentResponse.from(departmentRepository.saveAndFlush(department));
    }

    @Transactional
    public DepartmentResponse update(Integer departmentId, DepartmentRequest request) {
        Department department = load(departmentId);
        String name = request.name().trim();
        if (departmentRepository.existsByNameAndDepartmentIdNot(name, departmentId)) {
            throw ApiException.conflict(DUPLICATE_NAME);
        }
        department.setName(name);
        department.setDescription(UserService.blankToNull(request.description()));
        departmentRepository.flush();   // olası DB hatası bu metotta ve anlamlı mesajla oluşsun
        return DepartmentResponse.from(department);
    }

    @Transactional
    public DepartmentResponse changeStatus(Integer departmentId, boolean active) {
        Department department = load(departmentId);
        if (department.isActive() == active) {
            return DepartmentResponse.from(department);
        }
        if (!active && employeeRepository.existsByDepartment_DepartmentIdAndActiveTrue(departmentId)) {
            throw ApiException.conflict(
                    "Aktif çalışanı olan departman pasife alınamaz; önce çalışanları başka departmana taşıyın veya pasife alın");
        }
        department.setActive(active);
        departmentRepository.flush();
        return DepartmentResponse.from(department);
    }

    public boolean isActive(Integer departmentId) {
        return load(departmentId).isActive();
    }

    /** Çalışan oluşturma/taşıma için: departman var ve aktif olmalı. */
    Department loadActive(Integer departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> ApiException.badRequest("Departman bulunamadı: " + departmentId));
        if (!department.isActive()) {
            throw ApiException.conflict("Pasif departmana çalışan eklenemez veya taşınamaz");
        }
        return department;
    }

    private Department load(Integer departmentId) {
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> ApiException.notFound("Departman bulunamadı: " + departmentId));
    }

    static final String DUPLICATE_NAME = "Bu isimde bir departman zaten var";
}
