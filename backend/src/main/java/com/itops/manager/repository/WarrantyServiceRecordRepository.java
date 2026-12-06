package com.itops.manager.repository;

import com.itops.manager.entity.WarrantyServiceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/** warranty_service_records tablosu için Spring Data JPA deposu. */
public interface WarrantyServiceRecordRepository extends JpaRepository<WarrantyServiceRecord, Integer> {
}
