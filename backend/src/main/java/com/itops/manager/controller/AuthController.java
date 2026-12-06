package com.itops.manager.controller;

import com.itops.manager.dto.ChangePasswordRequest;
import com.itops.manager.dto.LoginRequest;
import com.itops.manager.dto.LoginResponse;
import com.itops.manager.dto.MessageResponse;
import com.itops.manager.dto.ProfileUpdateRequest;
import com.itops.manager.dto.RegisterRequest;
import com.itops.manager.dto.UserResponse;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Kimlik doğrulama uçları (/api/v1/auth): giriş, kayıt başvurusu, çıkış, parola değiştirme, kendi profilim. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String REGISTER_MESSAGE =
            "Başvurunuz alındıysa Admin onayından sonra giriş yapabilirsiniz";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** Her durumda aynı 202 cevabı (e-postanın kayıtlı olup olmadığı belli olmaz). */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return new MessageResponse(REGISTER_MESSAGE);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.me(user.userId());
    }

    @PutMapping("/me")
    public UserResponse updateMe(@AuthenticationPrincipal AuthenticatedUser user,
                                 @Valid @RequestBody ProfileUpdateRequest request) {
        return authService.updateMyProfile(user.userId(), request);
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser user,
                               @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(user.userId(), request);
    }

    /**
     * Durumsuz logout: sunucu tarafında yapılacak bir şey yok, istemci tokeni siler.
     * Token süresi dolana kadar (JWT_EXPIRATION, varsayılan 30 dk) teknik olarak geçerli kalır.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
    }
}
