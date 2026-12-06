package com.itops.manager.repository;

import com.itops.manager.entity.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

/** suppliers (tedarikçi) tablosu için Spring Data JPA deposu. */
public interface SupplierRepository extends JpaRepository<Supplier, Integer> {

    boolean existsByName(String name);

    boolean existsByNameAndSupplierIdNot(String name, Integer supplierId);
}
