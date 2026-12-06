package com.itops.manager.repository;

import com.itops.manager.entity.Purchase;
import org.springframework.data.jpa.repository.JpaRepository;

/** purchases (satın alma / fatura) tablosu için Spring Data JPA deposu. */
public interface PurchaseRepository extends JpaRepository<Purchase, Integer> {

    boolean existsBySupplierIdAndInvoiceNumber(Integer supplierId, String invoiceNumber);
}
