package com.itops.manager.repository;

import com.itops.manager.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** departments tablosu için Spring Data JPA deposu. */
public interface DepartmentRepository extends JpaRepository<Department, Integer> {

    List<Department> findAllByOrderByNameAsc();

    List<Department> findByActiveOrderByNameAsc(boolean active);

    /** uq_departments_name büyük/küçük harfe duyarlıdır; on kontrol de aynı şekilde birebir karşılaştırır. */
    boolean existsByName(String name);

    boolean existsByNameAndDepartmentIdNot(String name, Integer departmentId);
}
