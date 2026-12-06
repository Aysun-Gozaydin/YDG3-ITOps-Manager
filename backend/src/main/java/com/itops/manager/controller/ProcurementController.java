package com.itops.manager.controller;

import com.itops.manager.dto.CatalogDtos.PurchaseDetail;
import com.itops.manager.dto.CatalogDtos.PurchaseItem;
import com.itops.manager.dto.CatalogDtos.PurchaseRequest;
import com.itops.manager.dto.CatalogDtos.SupplierItem;
import com.itops.manager.dto.CatalogDtos.SupplierRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.CatalogService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Tedarikçiler (/api/v1/suppliers) ve satın almalar (/api/v1/purchases).
 * GET: ADMIN + IT_STAFF. POST/PUT: yalnızca ADMIN (SecurityConfig). Silme yok.
 */
@RestController
@RequestMapping("/api/v1")
public class ProcurementController {

    private final CatalogService catalogService;

    public ProcurementController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/suppliers")
    public List<SupplierItem> suppliers(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) Boolean active) {
        return catalogService.suppliers(q, active);
    }

    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierItem createSupplier(@AuthenticationPrincipal AuthenticatedUser caller,
                                       @Valid @RequestBody SupplierRequest r) {
        return catalogService.createSupplier(caller, r);
    }

    @PutMapping("/suppliers/{id:\\d+}")
    public SupplierItem updateSupplier(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                       @Valid @RequestBody SupplierRequest r) {
        return catalogService.updateSupplier(caller, id, r);
    }

    @GetMapping("/purchases")
    public PageResponse<PurchaseItem> purchases(@RequestParam(required = false) Integer supplierId,
                                                @RequestParam(required = false) String q, Pageable pageable) {
        return catalogService.purchases(supplierId, q, pageable);
    }

    @GetMapping("/purchases/{id:\\d+}")
    public PurchaseDetail purchase(@PathVariable Integer id) {
        return catalogService.purchase(id);
    }

    @PostMapping("/purchases")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseDetail createPurchase(@AuthenticationPrincipal AuthenticatedUser caller,
                                         @Valid @RequestBody PurchaseRequest r) {
        return catalogService.createPurchase(caller, r);
    }
}
