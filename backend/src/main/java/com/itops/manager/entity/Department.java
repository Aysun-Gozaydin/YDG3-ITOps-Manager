package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;

import java.time.OffsetDateTime;

/**
 * departments tablosu (database/01_schema.sql, tablo 1).
 * Kurallar (ad boş olamaz, ad tekil) veritabanında CHECK/UNIQUE ile korunur.
 * Departman silinmez; is_active = false yapılır.
 */
@Entity
@Table(name = "departments")
public class Department {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // GENERATED ALWAYS AS IDENTITY
    @Column(name = "department_id")
    private Integer departmentId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    // DEFAULT now(): değeri veritabanı üretir, Hibernate INSERT sonrası geri okur.
    @Generated
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public Integer getDepartmentId() { return departmentId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
}
