package com.itops.manager.controller;

import com.itops.manager.TestData;
import com.itops.manager.TestSecrets;
import com.itops.manager.config.ClockConfig;
import com.itops.manager.config.SecurityConfig;
import com.itops.manager.dto.AssetDtos.AssetDetail;
import com.itops.manager.dto.AssetDtos.AssetListItem;
import com.itops.manager.service.CatalogService;
import java.math.BigDecimal;
import java.util.Map;
import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.PhysicalCondition;
import com.itops.manager.entity.SpecType;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import com.itops.manager.repository.AssetCategoryRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AppUserDetailsService;
import com.itops.manager.security.JwtService;
import com.itops.manager.service.AssetService;
import com.itops.manager.service.InsightService;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

/** Cihaz endpoint'lerinin rol matrisi ve doğrulama. Veritabanı YOK (servis mock). */
@WebMvcTest(controllers = {AssetController.class, AssetCategoryController.class})
@Import({SecurityConfig.class, JwtService.class, AppUserDetailsService.class, ClockConfig.class})
class AssetWebMvcTest {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    private static final String CREATE_BODY = "{\"assetTag\":\"LT-1\",\"categoryId\":1,\"brand\":\"Dell\",\"model\":\"X\"}";
    private static final String UPDATE_BODY = "{\"assetTag\":\"LT-1\",\"brand\":\"Dell\",\"model\":\"X\",\"physicalCondition\":\"GOOD\"}";
    private static final String STATUS_BODY = "{\"status\":\"FAULTY\"}";

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;

    @MockitoBean AssetService assetService;
    @MockitoBean AssetCategoryRepository categoryRepository;
    @MockitoBean CatalogService catalogService;
    @MockitoBean InsightService insightService;   // AssetController /timeline ucu için
    @MockitoBean UserRepository userRepository;

    private String token(int id, UserRole role) {
        User user = TestData.user(id, role, AccountStatus.ACTIVE, "$2a$04$" + "x".repeat(53));
        when(userRepository.findByIdWithEmployee(id)).thenReturn(Optional.of(user));
        return jwtService.generateToken(id);
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private static AssetDetail asset() {
        return new AssetDetail(5, "LT-5", 1, "Dizüstü", SpecType.COMPUTER, null, null, null, null, null, null, null,
                "Dell", "X", null, null, null, null, "NO_WARRANTY", null, PhysicalCondition.GOOD, AssetStatus.ASSIGNED,
                null, null, null, null, null, null, null, BigDecimal.ZERO, Map.of(), OffsetDateTime.now(), OffsetDateTime.now());
    }

    private static AssetListItem item() {
        return new AssetListItem(5, "LT-5", 1, "Dizüstü", SpecType.COMPUTER, "Dell", "X", null, AssetStatus.ASSIGNED,
                PhysicalCondition.GOOD, null, null, 30, "Ayşe Çelik", null, null, "NO_WARRANTY");
    }

    @Test
    void anonymousGets401() throws Exception {
        mvc.perform(get("/api/v1/assets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/assets/my")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/asset-categories")).andExpect(status().isUnauthorized());
    }

    @Test
    void employeeCannotListOrModifyAssets() throws Exception {
        String t = token(20, UserRole.EMPLOYEE);
        mvc.perform(as(t, get("/api/v1/assets"))).andExpect(status().isForbidden());
        mvc.perform(as(t, get("/api/v1/assets?status=AVAILABLE"))).andExpect(status().isForbidden());
        mvc.perform(as(t, post("/api/v1/assets")).content(CREATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, put("/api/v1/assets/5")).content(UPDATE_BODY)).andExpect(status().isForbidden());
        mvc.perform(as(t, patch("/api/v1/assets/5/status")).content(STATUS_BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(assetService);
    }

    @Test
    void employeeSingleAssetAndMyAssetsGoToServiceWithCaller() throws Exception {
        String t = token(21, UserRole.EMPLOYEE);
        when(assetService.get(argThat(c -> c != null && c.userId() == 21), eq(5))).thenReturn(asset());
        when(assetService.myAssets(argThat(c -> c != null && c.userId() == 21))).thenReturn(List.of(item()));
        mvc.perform(as(t, get("/api/v1/assets/5"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.assetTag").value("LT-5"));
        mvc.perform(as(t, get("/api/v1/assets/my"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].assetId").value(5));
        mvc.perform(as(t, get("/api/v1/asset-categories"))).andExpect(status().isOk());
    }

    @Test
    void itStaffCanCreateUpdateAndChangeStatus() throws Exception {
        String t = token(22, UserRole.IT_STAFF);
        when(assetService.create(any(), any())).thenReturn(asset());
        mvc.perform(as(t, post("/api/v1/assets")).content(CREATE_BODY)).andExpect(status().isCreated());
        mvc.perform(as(t, put("/api/v1/assets/5")).content(UPDATE_BODY)).andExpect(status().isOk());
        mvc.perform(as(t, patch("/api/v1/assets/5/status")).content(STATUS_BODY)).andExpect(status().isOk());
        mvc.perform(as(t, get("/api/v1/assets?status=FAULTY&categoryId=1"))).andExpect(status().isOk());
        verify(assetService).list(eq(AssetStatus.FAULTY), eq(1), isNull(), isNull(), isNull(), any());
        verify(assetService).changeStatus(argThat(c -> c.userId() == 22), eq(5), eq(AssetStatus.FAULTY));
    }

    @Test
    void validationAndBadEnumGive400AndThereIsNoDelete() throws Exception {
        String t = token(23, UserRole.ADMIN);
        mvc.perform(as(t, post("/api/v1/assets")).content("{\"assetTag\":\" \",\"brand\":\"Dell\",\"model\":\"X\",\"purchasePrice\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.assetTag").exists())
                .andExpect(jsonPath("$.fieldErrors.categoryId").exists())
                .andExpect(jsonPath("$.fieldErrors.purchasePrice").exists());
        mvc.perform(as(t, patch("/api/v1/assets/5/status")).content("{\"status\":\"BROKEN\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(as(t, get("/api/v1/assets?status=BROKEN"))).andExpect(status().isBadRequest());
        mvc.perform(as(t, delete("/api/v1/assets/5"))).andExpect(status().is4xxClientError());
        verifyNoInteractions(assetService);
    }

    @Test
    void onlyAdminCanAddLocationAndEmployeeCannotSeeLocationHistory() throws Exception {
        String body = "{\"building\":\"A Blok\",\"floor\":\"2\",\"room\":\"201\"}";
        mvc.perform(as(token(24, UserRole.IT_STAFF), post("/api/v1/assets/5/locations")).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(as(token(25, UserRole.EMPLOYEE), post("/api/v1/assets/5/locations")).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(as(token(25, UserRole.EMPLOYEE), get("/api/v1/assets/5/locations")))
                .andExpect(status().isForbidden());
        mvc.perform(as(token(26, UserRole.ADMIN), post("/api/v1/assets/5/locations")).content(body))
                .andExpect(status().isCreated());
        verify(assetService).addLocation(argThat(c -> c.userId() == 26), eq(5), any());
    }

    @Test
    void employeeCannotWriteCategoriesOrSeeSuppliers() throws Exception {
        String t = token(27, UserRole.EMPLOYEE);
        mvc.perform(as(t, post("/api/v1/asset-categories")).content("{\"name\":\"X\",\"specType\":\"NONE\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(catalogService);
    }
}
