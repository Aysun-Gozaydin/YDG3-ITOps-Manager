package com.itops.manager.controller;

import com.itops.manager.dto.ActiveStatusRequest;
import com.itops.manager.dto.EmployeeCreateRequest;
import com.itops.manager.dto.EmployeeResponse;
import com.itops.manager.dto.EmployeeUpdateRequest;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.EmployeeService;
import jakarta.validation.Valid;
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

import java.util.List;

/**
 * GET liste: ADMIN + IT_STAFF. GET tek kayıt: tüm roller (EMPLOYEE yalnızca kendisi, EmployeeService).
 * POST/PUT/PATCH: yalnızca ADMIN (SecurityConfig). Silme endpoint'i yoktur.
 */
@RestController
@RequestMapping("/api/v1/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    public List<EmployeeResponse> list(@RequestParam(required = false) Integer departmentId,
                                       @RequestParam(required = false) Boolean active) {
        return employeeService.list(departmentId, active);
    }

    @GetMapping("/{employeeId}")
    public EmployeeResponse get(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer employeeId) {
        return employeeService.get(caller, employeeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeResponse create(@Valid @RequestBody EmployeeCreateRequest request) {
        return employeeService.create(request);
    }

    @PutMapping("/{employeeId}")
    public EmployeeResponse update(@PathVariable Integer employeeId, @Valid @RequestBody EmployeeUpdateRequest request) {
        return employeeService.update(employeeId, request);
    }

    @PatchMapping("/{employeeId}/status")
    public EmployeeResponse changeStatus(@PathVariable Integer employeeId, @Valid @RequestBody ActiveStatusRequest request) {
        return employeeService.changeStatus(employeeId, request.active());
    }
}
