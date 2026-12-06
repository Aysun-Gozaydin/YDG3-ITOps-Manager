package com.itops.manager.controller;

import com.itops.manager.dto.CatalogDtos.CategoryItem;
import com.itops.manager.dto.CatalogDtos.CategoryRequest;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.CatalogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** GET: tüm roller. POST/PUT: ADMIN + IT_STAFF (SecurityConfig). Silme yok. */
@RestController
@RequestMapping("/api/v1/asset-categories")
public class AssetCategoryController {

    private final CatalogService catalogService;

    public AssetCategoryController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public List<CategoryItem> list() {
        return catalogService.categories();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryItem create(@AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody CategoryRequest r) {
        return catalogService.createCategory(caller, r);
    }

    @PutMapping("/{id:\\d+}")
    public CategoryItem update(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                               @Valid @RequestBody CategoryRequest r) {
        return catalogService.updateCategory(caller, id, r);
    }
}
