package com.itops.manager.controller;

import com.itops.manager.dto.AssignmentDtos.AssignRequest;
import com.itops.manager.dto.AssignmentDtos.AssignmentItem;
import com.itops.manager.dto.AssignmentDtos.ReturnRequest;
import com.itops.manager.dto.AssignmentDtos.TransferRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.AssignmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Zimmetler.
 *  GET /api/v1/assignments (sayfalı, active/employeeId/assetId/q), POST, /{id}/return, /{id}/transfer: ADMIN + IT_STAFF.
 *  GET /api/v1/assignments/my, GET /{id}, POST /{id}/acknowledge: tüm roller (EMPLOYEE yalnızca kendi kaydı, Service).
 *  GET /api/v1/assets/{id}/assignments: ADMIN + IT_STAFF.
 *  GET /api/v1/employees/{id}/assignments: ADMIN + IT_STAFF; EMPLOYEE yalnızca kendisi.
 */
@RestController
@RequestMapping("/api/v1")
public class AssignmentController {

    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @GetMapping("/assignments")
    public PageResponse<AssignmentItem> list(@RequestParam(required = false) Boolean active,
                                             @RequestParam(required = false) Integer employeeId,
                                             @RequestParam(required = false) Integer assetId,
                                             @RequestParam(required = false) String q, Pageable pageable) {
        return service.list(active, employeeId, assetId, q, pageable);
    }

    @GetMapping("/assignments/my")
    public List<AssignmentItem> mine(@AuthenticationPrincipal AuthenticatedUser caller) {
        return service.mine(caller);
    }

    @GetMapping("/assignments/{id:\\d+}")
    public AssignmentItem get(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id) {
        return service.get(caller, id);
    }

    @PostMapping("/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentItem assign(@AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody AssignRequest r) {
        return service.assign(caller, r);
    }

    @PostMapping("/assignments/{id:\\d+}/return")
    public AssignmentItem returnAsset(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                      @Valid @RequestBody ReturnRequest r) {
        return service.returnAsset(caller, id, r);
    }

    @PostMapping("/assignments/{id:\\d+}/transfer")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentItem transfer(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                   @Valid @RequestBody TransferRequest r) {
        return service.transfer(caller, id, r);
    }

    @PostMapping("/assignments/{id:\\d+}/acknowledge")
    public AssignmentItem acknowledge(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id) {
        return service.acknowledge(caller, id);
    }

    @GetMapping("/assets/{assetId:\\d+}/assignments")
    public List<AssignmentItem> byAsset(@PathVariable Integer assetId) {
        return service.byAsset(assetId);
    }

    @GetMapping("/employees/{employeeId:\\d+}/assignments")
    public List<AssignmentItem> byEmployee(@AuthenticationPrincipal AuthenticatedUser caller,
                                           @PathVariable Integer employeeId) {
        return service.byEmployee(caller, employeeId);
    }
}
