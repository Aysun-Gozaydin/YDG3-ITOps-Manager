package com.itops.manager.controller;

import com.itops.manager.dto.UserCreateRequest;
import com.itops.manager.dto.UpdateRoleRequest;
import com.itops.manager.dto.UpdateStatusRequest;
import com.itops.manager.dto.UserResponse;
import com.itops.manager.dto.UserUpdateRequest;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.UserService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** GET: ADMIN + IT_STAFF. Diğerleri: yalnızca ADMIN (SecurityConfig). Silme endpoint'i yoktur. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserResponse> list() {
        return userService.list();
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable Integer userId) {
        return userService.get(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@AuthenticationPrincipal AuthenticatedUser admin,
                               @Valid @RequestBody UserCreateRequest request) {
        return userService.create(admin.userId(), request);
    }

    @PutMapping("/{userId}")
    public UserResponse update(@PathVariable Integer userId, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(userId, request);
    }

    @PatchMapping("/{userId}/role")
    public UserResponse changeRole(@AuthenticationPrincipal AuthenticatedUser admin, @PathVariable Integer userId,
                                   @Valid @RequestBody UpdateRoleRequest request) {
        return userService.changeRole(admin.userId(), userId, request.role());
    }

    /** Başvuru onayı (PENDING -> ACTIVE) ve reddi (PENDING -> DISABLED) da bu endpoint'tedir. */
    @PatchMapping("/{userId}/status")
    public UserResponse changeStatus(@AuthenticationPrincipal AuthenticatedUser admin, @PathVariable Integer userId,
                                     @Valid @RequestBody UpdateStatusRequest request) {
        return userService.changeStatus(admin.userId(), userId, request.status());
    }
}
