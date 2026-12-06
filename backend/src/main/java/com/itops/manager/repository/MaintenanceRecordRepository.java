package com.itops.manager.repository;

import com.itops.manager.entity.MaintenanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/** maintenance_records tablosu için Spring Data JPA deposu (yazma işlemleri; listeler MaintenanceQueryRepository'de). */
public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Integer> {
}
