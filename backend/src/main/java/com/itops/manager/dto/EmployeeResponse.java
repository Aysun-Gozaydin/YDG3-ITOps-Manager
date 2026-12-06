package com.itops.manager.dto;

import com.itops.manager.entity.Employee;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Çalışan bilgisi. Çağıran tarafta department yüklenmiş olmalıdır (join fetch veya aynı transaction). */
public record EmployeeResponse(
        Integer employeeId,
        Integer departmentId,
        String departmentName,
        String firstName,
        String lastName,
        String email,
        String phone,
        String jobTitle,
        LocalDate hireDate,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static EmployeeResponse from(Employee e) {
        var d = e.getDepartment();
        return new EmployeeResponse(e.getEmployeeId(), d.getDepartmentId(), d.getName(), e.getFirstName(),
                e.getLastName(), e.getEmail(), e.getPhone(), e.getJobTitle(), e.getHireDate(), e.isActive(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}
