package com.itops.manager.controller;

import com.itops.manager.dto.ActiveStatusRequest;
import com.itops.manager.dto.DepartmentRequest;
import com.itops.manager.dto.DepartmentResponse;
import com.itops.manager.service.DepartmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

/** GET: tüm roller. POST/PUT/PATCH: yalnızca ADMIN (SecurityConfig). Silme endpoint'i yoktur. */
@RestController
@RequestMapping("/api/v1/departments")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @GetMapping
    public List<DepartmentResponse> list(@RequestParam(required = false) Boolean active) {
        return departmentService.list(active);
    }

    @GetMapping("/{departmentId}")
    public DepartmentResponse get(@PathVariable Integer departmentId) {
        return departmentService.get(departmentId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentResponse create(@Valid @RequestBody DepartmentRequest request) {
        return departmentService.create(request);
    }

    @PutMapping("/{departmentId}")
    public DepartmentResponse update(@PathVariable Integer departmentId, @Valid @RequestBody DepartmentRequest request) {
        return departmentService.update(departmentId, request);
    }

    @PatchMapping("/{departmentId}/status")
    public DepartmentResponse changeStatus(@PathVariable Integer departmentId,
                                           @Valid @RequestBody ActiveStatusRequest request) {
        return departmentService.changeStatus(departmentId, request.active());
    }
}
