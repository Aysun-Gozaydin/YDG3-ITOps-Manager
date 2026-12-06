package com.itops.manager.controller;

import com.itops.manager.TestData;
import com.itops.manager.TestSecrets;
import com.itops.manager.config.ClockConfig;
import com.itops.manager.config.SecurityConfig;
import com.itops.manager.dto.LoginResponse;
import com.itops.manager.dto.UserResponse;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.LoginFailedException;
import com.itops.manager.exception.LoginFailedException.Reason;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AppUserDetailsService;
import com.itops.manager.security.JwtService;
import com.itops.manager.service.AuthService;
import com.itops.manager.service.HealthService;
import com.itops.manager.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Güvenlik kuralları (401/403, rol matrisi, parola değiştirme zorunluluğu) + hata cevap biçimi.
 * Veritabanı YOK: servisler ve UserRepository mock; JWT gerçek (rastgele test secret'i).
 */
@WebMvcTest(controllers = {AuthController.class, UserController.class, HealthController.class})
@Import({SecurityConfig.class, JwtService.class, AppUserDetailsService.class, ClockConfig.class})
class SecurityWebMvcTest {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    private static final String UPDATE_BODY =
            "{\"firstName\":\"Ad\",\"lastName\":\"Soyad\",\"phone\":\"0532\",\"jobTitle\":\"Uzman\"}";

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;

    @MockitoBean AuthService authService;
    @MockitoBean UserService userService;
    @MockitoBean HealthService healthService;
    @MockitoBean UserRepository userRepository;

    /** Veritabanında böyle bir kullanıcı varmış gibi davranır ve onun için token üretir. */
    private String tokenFor(int id, UserRole role, AccountStatus status, boolean mustChange) {
        User user = TestData.user(id, role, status, "$2a$04$" + "x".repeat(53));
        user.setMustChangePassword(mustChange);
        when(userRepository.findByIdWithEmployee(id)).thenReturn(Optional.of(user));
        return jwtService.generateToken(id);
    }

    private String token(int id, UserRole role) {
        return tokenFor(id, role, AccountStatus.ACTIVE, false);
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token);
    }

    private static UserResponse sampleUser() {
        return new UserResponse(2, 102, "user2@itops.local", "Ad", "Soyad", null, null, UserRole.EMPLOYEE,
                AccountStatus.ACTIVE, false, null, 1, OffsetDateTime.now(), OffsetDateTime.now());
    }

    // ------------------------------------------------------------------ herkese açık

    @Test
    void loginAndRegisterArePublic() throws Exception {
        when(authService.login(any())).thenReturn(new LoginResponse("t", "Bearer", 1800, UserRole.EMPLOYEE, false));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@itops.local\",\"password\":\"x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("t"));

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@itops.local\",\"password\":\"Parola-123\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(AuthController.REGISTER_MESSAGE));
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
    }

    @Test
    void loginFailuresReturnSameGenericMessageForEveryReason() throws Exception {
        for (Reason reason : Reason.values()) {
            doThrow(new LoginFailedException(reason)).when(authService).login(any());
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"a@itops.local\",\"password\":\"x\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value(LoginFailedException.PUBLIC_MESSAGE));
        }
    }

    @Test
    void invalidLoginBodyReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        verify(authService, never()).login(any());
    }

    // ------------------------------------------------------------------ 401

    @Test
    void protectedEndpointsRequireValidToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(auth(get("/api/v1/auth/me"), "bozuk.token.degeri")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/assets")).andExpect(status().isUnauthorized());   // tanımsız yol da kapalı
    }

    @Test
    void disabledPendingOrDeletedUsersTokenIsRejected() throws Exception {
        String disabled = tokenFor(2, UserRole.ADMIN, AccountStatus.DISABLED, false);
        mvc.perform(auth(get("/api/v1/auth/me"), disabled)).andExpect(status().isUnauthorized());

        String pending = tokenFor(3, UserRole.EMPLOYEE, AccountStatus.PENDING, false);
        mvc.perform(auth(get("/api/v1/auth/me"), pending)).andExpect(status().isUnauthorized());

        when(userRepository.findByIdWithEmployee(4)).thenReturn(Optional.empty());
        mvc.perform(auth(get("/api/v1/auth/me"), jwtService.generateToken(4))).andExpect(status().isUnauthorized());
    }

    @Test
    void inactiveEmployeeOrLockedUsersTokenIsRejected() throws Exception {
        String inactive = token(5, UserRole.EMPLOYEE);
        userRepository.findByIdWithEmployee(5).get().getEmployee().setActive(false);
        mvc.perform(auth(get("/api/v1/auth/me"), inactive)).andExpect(status().isUnauthorized());

        String locked = token(6, UserRole.EMPLOYEE);
        userRepository.findByIdWithEmployee(6).get().setLockedUntil(OffsetDateTime.now().plusMinutes(10));
        mvc.perform(auth(get("/api/v1/auth/me"), locked)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ must_change_password

    @Test
    void mustChangePasswordTokenOnlyWorksForMeChangePasswordAndLogout() throws Exception {
        String token = tokenFor(7, UserRole.ADMIN, AccountStatus.ACTIVE, true);
        when(authService.me(7)).thenReturn(sampleUser());

        mvc.perform(auth(get("/api/v1/auth/me"), token)).andExpect(status().isOk());
        mvc.perform(auth(post("/api/v1/auth/change-password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Eski-Parola-1\",\"newPassword\":\"Yeni-Parola-1\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(auth(post("/api/v1/auth/logout"), token)).andExpect(status().isNoContent());

        // Profil güncelleme de parola değiştirilene kadar kapalı (istisna yalnızca GET /me)
        mvc.perform(auth(put("/api/v1/auth/me"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"1\"}")).andExpect(status().isForbidden());

        // ADMIN olsa bile parolasını değiştirmeden başka hiçbir yere erişemez
        mvc.perform(auth(get("/api/v1/users"), token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Devam etmeden önce parolanızı değiştirmelisiniz"));
        mvc.perform(auth(get("/api/health"), token)).andExpect(status().isOk());   // herkese açık kalır
        verify(userService, never()).list();
    }

    // ------------------------------------------------------------------ rol matrisi

    @Test
    void employeeCannotAccessUserManagement() throws Exception {
        String token = token(8, UserRole.EMPLOYEE);
        mvc.perform(auth(get("/api/v1/users"), token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bu işlem için yetkiniz yok"));
        mvc.perform(auth(get("/api/v1/users/1"), token)).andExpect(status().isForbidden());
        mvc.perform(auth(put("/api/v1/users/1"), token).contentType(MediaType.APPLICATION_JSON)
                .content(UPDATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(auth(patch("/api/v1/users/1/status"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}")).andExpect(status().isForbidden());
    }

    @Test
    void employeeCanUpdateOwnPhoneOnly() throws Exception {
        String token = token(12, UserRole.EMPLOYEE);
        when(authService.updateMyProfile(eq(12), any())).thenReturn(sampleUser());
        mvc.perform(auth(put("/api/v1/auth/me"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0532 000 00 00\"}")).andExpect(status().isOk());
        verify(authService).updateMyProfile(eq(12), any());   // kimlik tokendan, istemci başkasını seçemez
    }

    @Test
    void itStaffCanReadUsersButNotModify() throws Exception {
        String token = token(9, UserRole.IT_STAFF);
        when(userService.list()).thenReturn(List.of(sampleUser()));
        when(userService.get(2)).thenReturn(sampleUser());

        mvc.perform(auth(get("/api/v1/users"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("user2@itops.local"))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$[0].failedLoginAttempts").doesNotExist())
                .andExpect(jsonPath("$[0].lockedUntil").doesNotExist());
        mvc.perform(auth(get("/api/v1/users/2"), token)).andExpect(status().isOk());

        mvc.perform(auth(post("/api/v1/users"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":1,\"role\":\"EMPLOYEE\",\"temporaryPassword\":\"Gecici-Parola-1\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(auth(put("/api/v1/users/2"), token).contentType(MediaType.APPLICATION_JSON)
                .content(UPDATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(auth(patch("/api/v1/users/2/role"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
        mvc.perform(auth(patch("/api/v1/users/2/status"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DISABLED\"}")).andExpect(status().isForbidden());
        verify(userService, never()).update(anyInt(), any());
        verify(userService, never()).changeRole(anyInt(), anyInt(), any());
        verify(userService, never()).changeStatus(anyInt(), anyInt(), any());
    }

    @Test
    void adminCanModifyUsersAndActsAsHimself() throws Exception {
        String token = token(10, UserRole.ADMIN);
        when(userService.changeStatus(10, 2, AccountStatus.ACTIVE)).thenReturn(sampleUser());
        when(userService.changeRole(10, 2, UserRole.IT_STAFF)).thenReturn(sampleUser());
        when(userService.update(eq(2), any())).thenReturn(sampleUser());

        mvc.perform(auth(patch("/api/v1/users/2/status"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}")).andExpect(status().isOk());
        mvc.perform(auth(put("/api/v1/users/2"), token).contentType(MediaType.APPLICATION_JSON)
                .content(UPDATE_BODY)).andExpect(status().isOk());
        mvc.perform(auth(patch("/api/v1/users/2/role"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"IT_STAFF\"}")).andExpect(status().isOk());
        verify(userService).changeStatus(eq(10), eq(2), eq(AccountStatus.ACTIVE));   // adminId tokendan, istemciden değil
    }

    @Test
    void userUpdateValidatesRequiredFields() throws Exception {
        String token = token(13, UserRole.ADMIN);
        mvc.perform(auth(put("/api/v1/users/2"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\" \",\"lastName\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.firstName").exists());
        verify(userService, never()).update(anyInt(), any());
    }

    @Test
    void invalidEnumValueIs400() throws Exception {
        String token = token(11, UserRole.ADMIN);
        mvc.perform(auth(patch("/api/v1/users/2/role"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());
    }
}
