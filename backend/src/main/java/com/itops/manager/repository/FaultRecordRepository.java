package com.itops.manager.repository;

import com.itops.manager.entity.FaultRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/** fault_records tablosu için Spring Data JPA deposu (yazma işlemleri; listeler MaintenanceQueryRepository'de). */
public interface FaultRecordRepository extends JpaRepository<FaultRecord, Integer> {
}
