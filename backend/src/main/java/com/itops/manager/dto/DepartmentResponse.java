package com.itops.manager.dto;

import com.itops.manager.entity.Department;

import java.time.OffsetDateTime;

/** Departman bilgisi. Çalışan sayısı gibi kurumsal rapor verisi BILEREK yoktur (EMPLOYEE de bu DTO'yu görür). */
public record DepartmentResponse(
        Integer departmentId,
        String name,
        String description,
        boolean active,
        OffsetDateTime createdAt) {

    public static DepartmentResponse from(Department d) {
        return new DepartmentResponse(d.getDepartmentId(), d.getName(), d.getDescription(), d.isActive(), d.getCreatedAt());
    }
}
