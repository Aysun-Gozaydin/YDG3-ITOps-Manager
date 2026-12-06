package com.itops.manager.service;

import com.itops.manager.dto.EmployeeCreateRequest;
import com.itops.manager.dto.EmployeeResponse;
import com.itops.manager.dto.EmployeeUpdateRequest;
import com.itops.manager.entity.Department;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Çalışan yönetimi.
 *  - Liste: ADMIN + IT_STAFF (SecurityConfig).  Tek kayıt: ADMIN + IT_STAFF hepsi, EMPLOYEE yalnızca kendisi (burada).
 *  - Oluşturma / güncelleme / aktiflik: yalnızca ADMIN (SecurityConfig).
 *  - Fiziksel silme yoktur (DB'de trg_employees_no_delete de engeller).
 *  - E-posta (giriş adı) oluşturmada küçük harfe çevrilir, sonra değiştirilemez.
 *
 * Çalışanın ad/soyad/telefon/unvan güncellemesinin TEK yeri applyProfile'dir;
 * PUT /api/v1/users/{id} (UserService.update) da bunu çağırır.
 *
 * Veritabaninin zorladığı kurallar (burada önce kontrol edilip anlamlı mesaja çevrilir):
 *  - Iade edilmemiş zimmeti olan çalışan pasife alınamaz (fn_employees_deactivate).
 *  - Pasife alınan çalışanın hesabı otomatik DISABLED olur (fn_employees_deactivate; Java tekrar YAPMAZ).
 *  - E-posta tekil ve küçük harf (uq_employees_email, ck_employees_email_lowercase).
 * Yalnızca Service'in zorladığı kurallar:
 *  - Son aktif ADMIN'in çalışan kaydı pasife alınamaz (aksi halde trigger hesabı kapatır, sistemde ADMIN kalmaz).
 *  - Pasif departmana çalışan eklenemez / taşınamaz; pasif departmandaki çalışan aktifleştirilemez.
 */
@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final DepartmentService departmentService;
    private final LastAdminGuard lastAdminGuard;

    public EmployeeService(EmployeeRepository employeeRepository, UserRepository userRepository,
                           DepartmentService departmentService, LastAdminGuard lastAdminGuard) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.departmentService = departmentService;
        this.lastAdminGuard = lastAdminGuard;
    }

    /** Filtreler isteğe bağlı (null = filtre yok). */
    @Transactional(readOnly = true)
    public List<EmployeeResponse> list(Integer departmentId, Boolean active) {
        return employeeRepository.search(departmentId, active).stream().map(EmployeeResponse::from).toList();
    }

    /** Satır bazlı görünürlük: EMPLOYEE yalnızca kendi kaydını görür. */
    @Transactional(readOnly = true)
    public EmployeeResponse get(AuthenticatedUser caller, Integer employeeId) {
        if (caller.role() == UserRole.EMPLOYEE) {
            Integer own = userRepository.findEmployeeIdByUserId(caller.userId()).orElse(null);
            if (!employeeId.equals(own)) {
                throw ApiException.forbidden("Yalnızca kendi çalışan kaydınızı görebilirsiniz");
            }
        }
        return EmployeeResponse.from(load(employeeId));
    }

    @Transactional
    public EmployeeResponse create(EmployeeCreateRequest request) {
        Department department = departmentService.loadActive(request.departmentId());
        String email = EmailNormalizer.normalize(request.email());
        if (employeeRepository.existsByEmail(email)) {
            throw ApiException.conflict(DUPLICATE_EMAIL);
        }
        Employee employee = new Employee();
        employee.setDepartment(department);
        employee.setEmail(email);
        employee.setHireDate(request.hireDate());
        applyProfile(employee, request.firstName(), request.lastName(), request.phone(), request.jobTitle());
        return EmployeeResponse.from(employeeRepository.saveAndFlush(employee));
    }

    /** E-posta ve aktiflik burada değişmez. */
    @Transactional
    public EmployeeResponse update(Integer employeeId, EmployeeUpdateRequest request) {
        Employee employee = load(employeeId);
        if (!employee.getDepartment().getDepartmentId().equals(request.departmentId())) {
            employee.setDepartment(departmentService.loadActive(request.departmentId()));
        }
        employee.setHireDate(request.hireDate());
        applyProfile(employee, request.firstName(), request.lastName(), request.phone(), request.jobTitle());
        employeeRepository.flush();   // olası DB hatası bu metotta oluşsun (cevap updated_at'i güncel okur)
        return EmployeeResponse.from(employee);
    }

    /**
     * Ad/soyad/telefon/unvan güncellemesinin TEK yeri (EmployeeService.update ve UserService.update).
     * Boş telefon/unvan NULL olur; değerler kırpılır. E-posta, departman, aktiflik değişmez.
     */
    public void applyProfile(Employee employee, String firstName, String lastName, String phone, String jobTitle) {
        employee.setFirstName(firstName.trim());
        employee.setLastName(lastName.trim());
        employee.setPhone(UserService.blankToNull(phone));
        employee.setJobTitle(UserService.blankToNull(jobTitle));
    }

    /**
     * Aktif/pasif. Pasife alınca bağlı hesap DB trigger'i ile DISABLED olur.
     * Yeniden aktifleştirme hesabı ACMAZ; Admin hesabı ayrıca PATCH /api/v1/users/{id}/status ile açar.
     */
    @Transactional
    public EmployeeResponse changeStatus(Integer employeeId, boolean active) {
        Employee employee = load(employeeId);
        if (employee.isActive() == active) {
            return EmployeeResponse.from(employee);
        }
        if (active) {
            if (!employee.getDepartment().isActive()) {
                throw ApiException.conflict("Pasif departmandaki çalışan aktifleştirilemez; önce departmanını değiştirin");
            }
        } else {
            if (employeeRepository.hasActiveAssignment(employeeId)) {
                throw ApiException.conflict(ACTIVE_ASSIGNMENT);
            }
            Optional<User> account = userRepository.findByEmployee_EmployeeId(employeeId);
            if (account.isPresent() && account.get().isActiveAdmin()) {
                lastAdminGuard.ensureAnotherActiveAdmin(account.get().getUserId());
            }
        }
        employee.setActive(active);
        employeeRepository.flush();   // trigger burada çalışır (zimmet kontrolü + hesabı DISABLED yapma)
        return EmployeeResponse.from(employee);
    }

    private Employee load(Integer employeeId) {
        return employeeRepository.findByIdWithDepartment(employeeId)
                .orElseThrow(() -> ApiException.notFound("Çalışan bulunamadı: " + employeeId));
    }

    static final String DUPLICATE_EMAIL = "Bu e-posta adresi başka bir çalışana kayıtlı";
    static final String ACTIVE_ASSIGNMENT =
            "Zimmetli cihazı olan çalışan pasife alınamaz; önce cihazların iadesi alınmalı";
}
