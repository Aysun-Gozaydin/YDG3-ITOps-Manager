package com.itops.manager.controller;

import com.itops.manager.dto.AssetDtos.AssetCreateRequest;
import com.itops.manager.dto.AssetDtos.AssetDetail;
import com.itops.manager.dto.AssetDtos.AssetListItem;
import com.itops.manager.dto.AssetDtos.AssetUpdateRequest;
import com.itops.manager.dto.AssetDtos.LocationItem;
import com.itops.manager.dto.AssetDtos.LocationRequest;
import com.itops.manager.dto.AssetDtos.SpecRequest;
import com.itops.manager.dto.AssetStatusRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.AssetService;
import com.itops.manager.service.InsightService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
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

import java.util.Map;
/**
 * GET liste (sayfalı), POST, PUT, PATCH status, PUT specs, GET locations: ADMIN + IT_STAFF.
 * POST locations: YALNIZCA ADMIN.
 * GET /my ve GET /{id}: tüm roller (EMPLOYEE yalnızca kendisine zimmetli cihaz, AssetService).
 * Silme endpoint'i yoktur (cihaz RETIRED yapılır).
 */
@RestController
@RequestMapping("/api/v1/assets")
public class AssetController {

    private final AssetService assetService;
    private final InsightService insights;

    public AssetController(AssetService assetService, InsightService insights) {
        this.assetService = assetService;
        this.insights = insights;
    }

    /** Örnek: /api/v1/assets?status=AVAILABLE&categoryId=1&q=dell&page=0&size=20&sort=assetTag,asc */
    @GetMapping
    public PageResponse<AssetListItem> list(@RequestParam(required = false) AssetStatus status,
                                            @RequestParam(required = false) Integer categoryId,
                                            @RequestParam(required = false) Integer departmentId,
                                            @RequestParam(required = false) Integer holderId,
                                            @RequestParam(required = false) String q,
                                            Pageable pageable) {
        return assetService.list(status, categoryId, departmentId, holderId, q, pageable);
    }

    @GetMapping("/my")
    public List<AssetListItem> myAssets(@AuthenticationPrincipal AuthenticatedUser caller) {
        return assetService.myAssets(caller);
    }

    @GetMapping("/{assetId:\\d+}")
    public AssetDetail get(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer assetId) {
        return assetService.get(caller, assetId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssetDetail create(@AuthenticationPrincipal AuthenticatedUser caller,
                              @Valid @RequestBody AssetCreateRequest request) {
        return assetService.create(caller, request);
    }

    @PutMapping("/{assetId:\\d+}")
    public AssetDetail update(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer assetId,
                              @Valid @RequestBody AssetUpdateRequest request) {
        return assetService.update(caller, assetId, request);
    }

    @PutMapping("/{assetId:\\d+}/specs")
    public AssetDetail updateSpecs(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer assetId,
                                   @Valid @RequestBody SpecRequest request) {
        return assetService.updateSpecs(caller, assetId, request);
    }

    @PatchMapping("/{assetId:\\d+}/status")
    public AssetDetail changeStatus(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer assetId,
                                    @Valid @RequestBody AssetStatusRequest request) {
        return assetService.changeStatus(caller, assetId, request.status());
    }

    @GetMapping("/{assetId:\\d+}/locations")
    public List<LocationItem> locations(@PathVariable Integer assetId) {
        return assetService.locations(assetId);
    }

    @PostMapping("/{assetId:\\d+}/locations")
    @ResponseStatus(HttpStatus.CREATED)
    public List<LocationItem> addLocation(@AuthenticationPrincipal AuthenticatedUser caller,
                                          @PathVariable Integer assetId,
                                          @Valid @RequestBody LocationRequest request) {
        return assetService.addLocation(caller, assetId, request);
    }

    /** Cihaz yaşam döngüsü: tüm olaylar tek kronolojik akışta (ADMIN + IT_STAFF; SecurityConfig /assets/**). */
    @GetMapping("/{assetId:\\d+}/timeline")
    public List<Map<String, Object>> timeline(@PathVariable Integer assetId) {
        return insights.timeline(assetId);
    }
}
