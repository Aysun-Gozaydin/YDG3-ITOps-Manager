package com.itops.manager.controller;

import com.itops.manager.TestData;
import com.itops.manager.TestSecrets;
import com.itops.manager.config.ClockConfig;
import com.itops.manager.config.SecurityConfig;
import com.itops.manager.dto.DepartmentResponse;
import com.itops.manager.dto.EmployeeResponse;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AppUserDetailsService;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.security.JwtService;
import com.itops.manager.service.DepartmentService;
import com.itops.manager.service.EmployeeService;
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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Departman / çalışan endpoint'lerinin rol matrisi ve doğrulama. Veritabanı YOK (servisler mock).
 */
@WebMvcTest(controllers = {DepartmentController.class, EmployeeController.class})
@Import({SecurityConfig.class, JwtService.class, AppUserDetailsService.class, ClockConfig.class})
class EmployeeDepartmentWebMvcTest {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    private static final String DEPT_BODY = "{\"name\":\"Muhasebe\",\"description\":\"Mali işler\"}";
    private static final String EMP_CREATE_BODY = "{\"departmentId\":1,\"firstName\":\"Ali\",\"lastName\":\"Can\","
            + "\"email\":\"ali@itops.local\",\"hireDate\":\"2024-01-15\"}";
    private static final String EMP_UPDATE_BODY = "{\"departmentId\":1,\"firstName\":\"Ali\",\"lastName\":\"Can\","
            + "\"hireDate\":\"2024-01-15\"}";
    private static final String STATUS_BODY = "{\"active\":false}";

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;

    @MockitoBean DepartmentService departmentService;
    @MockitoBean EmployeeService employeeService;
    @MockitoBean UserRepository userRepository;

    private String token(int id, UserRole role) {
        User user = TestData.user(id, role, AccountStatus.ACTIVE, "$2a$04$" + "x".repeat(53));
        when(userRepository.findByIdWithEmployee(id)).thenReturn(Optional.of(user));
        return jwtService.generateToken(id);
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private static DepartmentResponse dept() {
        return new DepartmentResponse(1, "BT", null, true, OffsetDateTime.now());
    }

    private static EmployeeResponse emp() {
        return new EmployeeResponse(5, 1, "BT", "Ali", "Can", "ali@itops.local", null, null,
                LocalDate.of(2024, 1, 15), true, OffsetDateTime.now(), OffsetDateTime.now());
    }

    // ------------------------------------------------------------------ kimliksiz

    @Test
    void anonymousGets401() throws Exception {
        mvc.perform(get("/api/v1/departments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/employees/5")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ EMPLOYEE

    @Test
    void employeeCanReadDepartmentsButNotModify() throws Exception {
        String t = token(20, UserRole.EMPLOYEE);
        when(departmentService.list(null)).thenReturn(List.of(dept()));
        when(departmentService.get(1)).thenReturn(dept());
        mvc.perform(as(t, get("/api/v1/departments"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("BT"));
        mvc.perform(as(t, get("/api/v1/departments/1"))).andExpect(status().isOk());

        mvc.perform(as(t, post("/api/v1/departments")).content(DEPT_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, put("/api/v1/departments/1")).content(DEPT_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, patch("/api/v1/departments/1/status")).content(STATUS_BODY)).andExpect(status().isForbidden());
        verify(departmentService, never()).create(any());
        verify(departmentService, never()).changeStatus(anyInt(), anyBoolean());
    }

    @Test
    void employeeCannotListEmployeesOrModifyAny() throws Exception {
        String t = token(21, UserRole.EMPLOYEE);
        mvc.perform(as(t, get("/api/v1/employees"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bu işlem için yetkiniz yok"));
        mvc.perform(as(t, get("/api/v1/employees?departmentId=1"))).andExpect(status().isForbidden());
        mvc.perform(as(t, post("/api/v1/employees")).content(EMP_CREATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, put("/api/v1/employees/5")).content(EMP_UPDATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, patch("/api/v1/employees/5/status")).content(STATUS_BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(employeeService);
    }

    @Test
    void employeeSingleRecordGoesToServiceWithCallerFromToken() throws Exception {
        String t = token(22, UserRole.EMPLOYEE);
        when(employeeService.get(argThat(c -> c != null && c.userId() == 22), eq(5))).thenReturn(emp());
        when(employeeService.get(argThat(c -> c != null && c.userId() == 22), eq(6)))
                .thenThrow(ApiException.forbidden("Yalnızca kendi çalışan kaydınızı görebilirsiniz"));

        mvc.perform(as(t, get("/api/v1/employees/5"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ali@itops.local"));
        mvc.perform(as(t, get("/api/v1/employees/6"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Yalnızca kendi çalışan kaydınızı görebilirsiniz"));
    }

    // ------------------------------------------------------------------ IT_STAFF

    @Test
    void itStaffReadsEverythingButCannotModify() throws Exception {
        String t = token(30, UserRole.IT_STAFF);
        when(employeeService.list(1, true)).thenReturn(List.of(emp()));
        when(employeeService.get(any(AuthenticatedUser.class), eq(5))).thenReturn(emp());

        mvc.perform(as(t, get("/api/v1/employees?departmentId=1&active=true"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeId").value(5));
        verify(employeeService).list(1, true);
        mvc.perform(as(t, get("/api/v1/employees/5"))).andExpect(status().isOk());
        mvc.perform(as(t, get("/api/v1/departments"))).andExpect(status().isOk());

        mvc.perform(as(t, post("/api/v1/employees")).content(EMP_CREATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, put("/api/v1/employees/5")).content(EMP_UPDATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, patch("/api/v1/employees/5/status")).content(STATUS_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, post("/api/v1/departments")).content(DEPT_BODY)).andExpect(status().isForbidden());
        verify(employeeService, never()).create(any());
        verify(employeeService, never()).update(anyInt(), any());
        verify(employeeService, never()).changeStatus(anyInt(), anyBoolean());
    }

    // ------------------------------------------------------------------ ADMIN

    @Test
    void adminCanCreateUpdateAndChangeStatus() throws Exception {
        String t = token(40, UserRole.ADMIN);
        when(departmentService.create(any())).thenReturn(dept());
        when(employeeService.create(any())).thenReturn(emp());
        when(employeeService.update(eq(5), any())).thenReturn(emp());
        when(employeeService.changeStatus(5, false)).thenReturn(emp());

        mvc.perform(as(t, post("/api/v1/departments")).content(DEPT_BODY)).andExpect(status().isCreated());
        mvc.perform(as(t, post("/api/v1/employees")).content(EMP_CREATE_BODY)).andExpect(status().isCreated());
        mvc.perform(as(t, put("/api/v1/employees/5")).content(EMP_UPDATE_BODY)).andExpect(status().isOk());
        mvc.perform(as(t, patch("/api/v1/employees/5/status")).content(STATUS_BODY)).andExpect(status().isOk());
        verify(employeeService).changeStatus(5, false);
    }

    @Test
    void noPhysicalDeleteEndpoint() throws Exception {
        String t = token(41, UserRole.ADMIN);
        mvc.perform(as(t, delete("/api/v1/employees/5"))).andExpect(status().isMethodNotAllowed());
        mvc.perform(as(t, delete("/api/v1/departments/1"))).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void emailInUpdateBodyIsIgnored() throws Exception {
        String t = token(42, UserRole.ADMIN);
        when(employeeService.update(eq(5), any())).thenReturn(emp());
        mvc.perform(as(t, put("/api/v1/employees/5")).content(
                "{\"departmentId\":1,\"firstName\":\"A\",\"lastName\":\"B\",\"hireDate\":\"2024-01-15\","
                        + "\"email\":\"yeni@itops.local\"}")).andExpect(status().isOk());
        // DTO'da email alanı yok: servis yalnızca izinli alanları alır (derleme zamanı garantisi)
        verify(employeeService).update(eq(5), argThat(r -> r != null && r.firstName().equals("A")));
    }

    @Test
    void validationErrorsReturn400WithFieldErrors() throws Exception {
        String t = token(43, UserRole.ADMIN);
        mvc.perform(as(t, post("/api/v1/employees")).content("{\"firstName\":\" \",\"email\":\"gecersiz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.departmentId").exists())
                .andExpect(jsonPath("$.fieldErrors.firstName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.hireDate").exists());
        mvc.perform(as(t, patch("/api/v1/departments/1/status")).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.active").exists());
        mvc.perform(as(t, post("/api/v1/departments")).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(employeeService);
        verify(departmentService, never()).create(any());
    }

    @Test
    void invalidFilterValueIs400() throws Exception {
        String t = token(44, UserRole.ADMIN);
        mvc.perform(as(t, get("/api/v1/employees?departmentId=abc"))).andExpect(status().isBadRequest());
    }
}
