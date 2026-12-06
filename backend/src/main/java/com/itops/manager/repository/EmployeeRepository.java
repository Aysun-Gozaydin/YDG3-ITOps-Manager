package com.itops.manager.repository;

import com.itops.manager.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** employees tablosu için Spring Data JPA deposu. */
public interface EmployeeRepository extends JpaRepository<Employee, Integer> {

    /** E-posta çağırmadan önce toLowerCase(Locale.ROOT) ile küçültülmüş olmalıdır. */
    Optional<Employee> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Filtreler isteğe bağlıdır: null = filtre yok. Departman tek sorguda getirilir (N+1 yok). */
    @Query("select e from Employee e join fetch e.department d "
            + "where (:departmentId is null or d.departmentId = :departmentId) "
            + "and (:active is null or e.active = :active) "
            + "order by e.lastName, e.firstName, e.employeeId")
    List<Employee> search(@Param("departmentId") Integer departmentId, @Param("active") Boolean active);

    @Query("select e from Employee e join fetch e.department where e.employeeId = :employeeId")
    Optional<Employee> findByIdWithDepartment(@Param("employeeId") Integer employeeId);

    boolean existsByDepartment_DepartmentIdAndActiveTrue(Integer departmentId);

    /**
     * Çalışanın iade edilmemiş zimmeti var mi? (fn_employees_deactivate'in kontrolünün aynısı.)
     * Assignment entity'si henüz yok; bu yüzden native sorgu. Trigger son savunma hattıdır.
     */
    @Query(value = "select exists (select 1 from assignments where employee_id = :employeeId and returned_at is null)",
            nativeQuery = true)
    boolean hasActiveAssignment(@Param("employeeId") Integer employeeId);
}
