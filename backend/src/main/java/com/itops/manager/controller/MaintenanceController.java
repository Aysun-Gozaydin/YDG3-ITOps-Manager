package com.itops.manager.controller;

import com.itops.manager.dto.MaintenanceDtos.FaultCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.FaultItem;
import com.itops.manager.dto.MaintenanceDtos.FaultUpdateRequest;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceDetail;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceItem;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceStatusRequest;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceUpdateRequest;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceCompleteRequest;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceItem;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.repository.query.MaintenanceQueryRepository.MaintenanceFilter;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.FaultService;
import com.itops.manager.service.MaintenanceService;
import com.itops.manager.service.WarrantyServiceRecordService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Bakım (/maintenance), arıza (/faults), garanti servis (/warranty-services). Hepsi ADMIN + IT_STAFF. Silme yok.
 * Her konu kendi servisine gider: MaintenanceService, FaultService, WarrantyServiceRecordService.
 */
@RestController
@RequestMapping("/api/v1")
public class MaintenanceController {

    private final MaintenanceService maintenance;
    private final FaultService faults;
    private final WarrantyServiceRecordService warrantyServices;

    public MaintenanceController(MaintenanceService maintenance, FaultService faults,
                                 WarrantyServiceRecordService warrantyServices) {
        this.maintenance = maintenance;
        this.faults = faults;
        this.warrantyServices = warrantyServices;
    }

    /** Takvim için from/to (scheduled_date aralığı), mine=true: bana atanan. */
    @GetMapping("/maintenance")
    public PageResponse<MaintenanceItem> maintenance(@AuthenticationPrincipal AuthenticatedUser caller,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) Boolean open,
                                                     @RequestParam(required = false) String type,
                                                     @RequestParam(required = false) Integer assetId,
                                                     @RequestParam(required = false) Integer assigneeId,
                                                     @RequestParam(required = false) Boolean mine,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                     @RequestParam(required = false) String q, Pageable pageable) {
        Integer assignee = Boolean.TRUE.equals(mine) ? caller.employeeId() : assigneeId;
        return maintenance.listMaintenance(new MaintenanceFilter(status, open, type, assetId, assignee, from, to, q), pageable);
    }

    @GetMapping("/maintenance/{id:\\d+}")
    public MaintenanceDetail maintenance(@PathVariable Integer id) {
        return maintenance.getMaintenance(id);
    }

    @PostMapping("/maintenance")
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceDetail createMaintenance(@AuthenticationPrincipal AuthenticatedUser caller,
                                               @Valid @RequestBody MaintenanceCreateRequest r) {
        return maintenance.createMaintenance(caller, r);
    }

    @PutMapping("/maintenance/{id:\\d+}")
    public MaintenanceDetail updateMaintenance(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                               @Valid @RequestBody MaintenanceUpdateRequest r) {
        return maintenance.updateMaintenance(caller, id, r);
    }

    @PatchMapping("/maintenance/{id:\\d+}/status")
    public MaintenanceDetail maintenanceStatus(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                               @Valid @RequestBody MaintenanceStatusRequest r) {
        return maintenance.changeMaintenanceStatus(caller, id, r);
    }

    @GetMapping("/faults")
    public PageResponse<FaultItem> faults(@RequestParam(required = false) String status,
                                          @RequestParam(required = false) Boolean open,
                                          @RequestParam(required = false) Integer assetId,
                                          @RequestParam(required = false) String severity,
                                          @RequestParam(required = false) String q, Pageable pageable) {
        return faults.listFaults(status, open, assetId, severity, q, pageable);
    }

    @GetMapping("/faults/{id:\\d+}")
    public FaultItem fault(@PathVariable Integer id) {
        return faults.getFault(id);
    }

    @PostMapping("/faults")
    @ResponseStatus(HttpStatus.CREATED)
    public FaultItem createFault(@AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody FaultCreateRequest r) {
        return faults.createFault(caller, r);
    }

    @PutMapping("/faults/{id:\\d+}")
    public FaultItem updateFault(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                 @Valid @RequestBody FaultUpdateRequest r) {
        return faults.updateFault(caller, id, r);
    }

    @GetMapping("/warranty-services")
    public PageResponse<WarrantyServiceItem> warrantyServices(@RequestParam(required = false) String status,
                                                              @RequestParam(required = false) Integer assetId,
                                                              @RequestParam(required = false) String q, Pageable pageable) {
        return warrantyServices.listWarrantyServices(status, assetId, q, pageable);
    }

    @PostMapping("/warranty-services")
    @ResponseStatus(HttpStatus.CREATED)
    public WarrantyServiceItem createWarrantyService(@AuthenticationPrincipal AuthenticatedUser caller,
                                                     @Valid @RequestBody WarrantyServiceCreateRequest r) {
        return warrantyServices.createWarrantyService(caller, r);
    }

    @PatchMapping("/warranty-services/{id:\\d+}/complete")
    public WarrantyServiceItem completeWarrantyService(@AuthenticationPrincipal AuthenticatedUser caller,
                                                       @PathVariable Integer id,
                                                       @Valid @RequestBody WarrantyServiceCompleteRequest r) {
        return warrantyServices.completeWarrantyService(caller, id, r);
    }
}
