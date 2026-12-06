package com.itops.manager.service;

import com.itops.manager.dto.AssetDtos.AssetCreateRequest;
import com.itops.manager.dto.AssetDtos.AssetDetail;
import com.itops.manager.dto.AssetDtos.AssetUpdateRequest;
import com.itops.manager.dto.AssetDtos.LocationRequest;
import com.itops.manager.dto.AssetDtos.SpecRequest;
import com.itops.manager.repository.PurchaseRepository;
import com.itops.manager.repository.query.AssetQueryRepository;
import com.itops.manager.repository.query.AssetSpecRepository;
import com.itops.manager.entity.Asset;
import com.itops.manager.entity.AssetCategory;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.PhysicalCondition;
import com.itops.manager.entity.SpecType;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetCategoryRepository;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    private static final AuthenticatedUser IT = new AuthenticatedUser(2, "bt@itops.local", UserRole.IT_STAFF, false, true, true);
    private static final AuthenticatedUser EMP = new AuthenticatedUser(3, "c@itops.local", UserRole.EMPLOYEE, false, true, true);

    @Mock AssetRepository assetRepository;
    @Mock AssetCategoryRepository categoryRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock AuditLogService auditLogService;
    @Mock PurchaseRepository purchaseRepository;
    @Mock AssetQueryRepository queries;
    @Mock AssetSpecRepository specs;

    private AssetService service;
    private AssetCategory laptop;

    @BeforeEach
    void setUp() {
        service = new AssetService(assetRepository, categoryRepository, departmentRepository, purchaseRepository,
                queries, specs, new ActorResolver(userRepository), auditLogService);
        lenient().when(specs.find(any(), any())).thenReturn(Map.of());
        // Detay cevabı: sorgu katmanı taklit edilir, değerler bellekteki entity'den okunur.
        lenient().when(queries.detail(any(), any())).thenAnswer(inv -> assetRepository
                .findByIdWithDetails(inv.getArgument(0)).map(AssetServiceTest::detailOf));
        laptop = new AssetCategory();
        ReflectionTestUtils.setField(laptop, "categoryId", 1);
        laptop.setName("Dizüstü");
        laptop.setSpecType(SpecType.COMPUTER);
    }

    private Asset given(int id, AssetStatus status) {
        Asset a = new Asset();
        ReflectionTestUtils.setField(a, "assetId", id);
        a.setCategory(laptop);
        a.setAssetTag("LT-" + id);
        a.setBrand("Dell");
        a.setModel("Latitude");
        a.setPurchasePrice(new BigDecimal("1500.00"));
        a.setStatus(status);
        when(assetRepository.findByIdWithDetails(id)).thenReturn(Optional.of(a));
        return a;
    }

    static AssetDetail detailOf(Asset a) {
        return new AssetDetail(a.getAssetId(), a.getAssetTag(), a.getCategory().getCategoryId(), a.getCategory().getName(),
                a.getSpecType(), null, null, a.getPurchaseId(), null, null, null, null, a.getBrand(), a.getModel(),
                a.getSerialNumber(), a.getPurchasePrice(), a.getWarrantyStartDate(), a.getWarrantyEndDate(), "NO_WARRANTY",
                null, a.getPhysicalCondition(), a.getStatus(), a.getNotes(), null, null, null, null, null, null,
                BigDecimal.ZERO, Map.of(), null, null);
    }

    private static void assertApi(Runnable call, HttpStatus status, String messagePart) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class)
                .hasMessageContaining(messagePart)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(status));
    }

    private static AssetCreateRequest create(String tag, String serial, LocalDate ws, LocalDate we) {
        return new AssetCreateRequest(tag, 1, null, null, " Dell ", "Latitude", serial, new BigDecimal("1500"),
                ws, we, null, "  ", null);
    }

    private static AssetUpdateRequest update(String tag, Integer dept, BigDecimal price) {
        return new AssetUpdateRequest(tag, dept, null, "Dell", "Latitude", null, price, null, null,
                PhysicalCondition.GOOD, null, null);
    }

    // ------------------------------------------------------------------ oluşturma

    @Test
    void createCopiesSpecTypeFromCategoryStartsAvailableAndWritesAudit() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(laptop));
        when(assetRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Asset saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "assetId", 99);
            when(assetRepository.findByIdWithDetails(99)).thenReturn(Optional.of(saved));
            return saved;
        });

        var r = service.create(IT, create(" LT-9 ", "  ", null, null));

        assertThat(r.assetTag()).isEqualTo("LT-9");
        assertThat(r.brand()).isEqualTo("Dell");
        assertThat(r.serialNumber()).isNull();      // boş seri -> NULL (UNIQUE birden fazla NULL'a izin verir)
        assertThat(r.notes()).isNull();
        assertThat(r.specType()).isEqualTo(SpecType.COMPUTER);
        assertThat(r.status()).isEqualTo(AssetStatus.AVAILABLE);
        assertThat(r.physicalCondition()).isEqualTo(PhysicalCondition.GOOD);
        verify(auditLogService).record(eq(2), eq(AuditAction.CREATE), eq("assets"), any(), isNull(), any());
    }

    @Test
    void createRejectsDuplicateTagAndSerialBeforeDb() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(laptop));
        when(assetRepository.existsByAssetTag("LT-1")).thenReturn(true);
        assertApi(() -> service.create(IT, create("LT-1", null, null, null)), HttpStatus.CONFLICT, "etiketi");

        when(assetRepository.existsBySerialNumber("SN-1")).thenReturn(true);
        assertApi(() -> service.create(IT, create("LT-2", "SN-1", null, null)), HttpStatus.CONFLICT, "seri numarası");
        verify(assetRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void createValidatesWarrantyPairAndOrder() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(laptop));
        LocalDate d = LocalDate.of(2025, 1, 1);
        assertApi(() -> service.create(IT, create("LT-3", null, d, null)), HttpStatus.BAD_REQUEST, "birlikte");
        assertApi(() -> service.create(IT, create("LT-3", null, d, d.minusDays(1))), HttpStatus.BAD_REQUEST, "önce olamaz");
    }

    @Test
    void createRejectsUnknownCategoryAndInactiveDepartment() {
        when(categoryRepository.findById(1)).thenReturn(Optional.empty());
        assertApi(() -> service.create(IT, create("LT-4", null, null, null)), HttpStatus.BAD_REQUEST, "Kategori bulunamadı");

        when(categoryRepository.findById(1)).thenReturn(Optional.of(laptop));
        when(departmentRepository.findById(7)).thenReturn(Optional.of(DepartmentServiceTest.department(7, "Eski", false)));
        var req = new AssetCreateRequest("LT-5", 1, 7, null, "Dell", "X", null, null, null, null, null, null, null);
        assertApi(() -> service.create(IT, req), HttpStatus.CONFLICT, "Pasif departman");
    }

    // ------------------------------------------------------------------ güncelleme

    @Test
    void assignedAssetCannotBecomeShared() {
        given(5, AssetStatus.ASSIGNED);
        when(assetRepository.hasActiveAssignment(5)).thenReturn(true);
        assertApi(() -> service.update(IT, 5, update("LT-5", 3, null)), HttpStatus.CONFLICT, "Zimmetli cihaz ortak");
        verifyNoInteractions(auditLogService);
    }

    @Test
    void updateWithoutRealChangeWritesNoAudit() {
        given(6, AssetStatus.AVAILABLE);
        // 1500 ile 1500.00 aynı değer sayılır
        service.update(IT, 6, update("LT-6", null, new BigDecimal("1500")));
        verifyNoInteractions(auditLogService);
    }

    @Test
    void updateWritesOldAndNewValues() {
        given(7, AssetStatus.AVAILABLE);
        service.update(IT, 7, update("LT-7B", null, new BigDecimal("1500")));
        verify(auditLogService).record(eq(2), eq(AuditAction.UPDATE), eq("assets"), eq(7),
                argThat(m -> "LT-7".equals(m.get("assetTag"))),
                argThat(m -> "LT-7B".equals(m.get("assetTag"))));
    }

    // ------------------------------------------------------------------ elle durum

    @ParameterizedTest
    @EnumSource(value = AssetStatus.class, names = {"ASSIGNED", "IN_MAINTENANCE"})
    void systemStatusesCannotBeChosenManually(AssetStatus target) {
        assertApi(() -> service.changeStatus(IT, 1, target), HttpStatus.BAD_REQUEST, "otomatik");
        verifyNoInteractions(assetRepository, auditLogService);
    }

    @Test
    void assignedMaintenanceAndRetiredAssetsCannotChangeManually() {
        given(1, AssetStatus.ASSIGNED);
        given(2, AssetStatus.IN_MAINTENANCE);
        given(3, AssetStatus.RETIRED);
        assertApi(() -> service.changeStatus(IT, 1, AssetStatus.FAULTY), HttpStatus.CONFLICT, "önce iade");
        assertApi(() -> service.changeStatus(IT, 2, AssetStatus.AVAILABLE), HttpStatus.CONFLICT, "Bakımdaki");
        assertApi(() -> service.changeStatus(IT, 3, AssetStatus.AVAILABLE), HttpStatus.CONFLICT, "RETIRED");
        verifyNoInteractions(auditLogService);
    }

    @Test
    void manualStatusChangeIsAudited() {
        Asset a = given(4, AssetStatus.AVAILABLE);
        var r = service.changeStatus(IT, 4, AssetStatus.FAULTY);
        assertThat(r.status()).isEqualTo(AssetStatus.FAULTY);
        assertThat(a.getStatus()).isEqualTo(AssetStatus.FAULTY);
        verify(auditLogService).record(2, AuditAction.STATUS_CHANGE, "assets", 4,
                Map.of("status", "AVAILABLE"), Map.of("status", "FAULTY"));
    }

    @Test
    void sameStatusIsNoOp() {
        given(8, AssetStatus.FAULTY);
        service.changeStatus(IT, 8, AssetStatus.FAULTY);
        verify(assetRepository, never()).flush();
        verifyNoInteractions(auditLogService);
    }

    // ------------------------------------------------------------------ satır bazlı görünürlük

    @Test
    void employeeSeesOnlyOwnAssignedAssetWithoutPrice() {
        when(userRepository.findEmployeeIdByUserId(3)).thenReturn(Optional.of(30));
        when(assetRepository.isActivelyAssignedTo(9, 30)).thenReturn(false);
        assertApi(() -> service.get(EMP, 9), HttpStatus.FORBIDDEN, "zimmetli");

        given(10, AssetStatus.ASSIGNED);
        when(assetRepository.isActivelyAssignedTo(10, 30)).thenReturn(true);
        var r = service.get(EMP, 10);
        assertThat(r.assetId()).isEqualTo(10);
        assertThat(r.purchasePrice()).isNull();
    }

    @Test
    void staffSeesPrice() {
        given(11, AssetStatus.AVAILABLE);
        assertThat(service.get(IT, 11).purchasePrice()).isEqualByComparingTo("1500");
        verify(assetRepository, never()).isActivelyAssignedTo(anyInt(), anyInt());
    }

    @Test
    void myAssetsEmptyWithoutAssignments() {
        when(userRepository.findEmployeeIdByUserId(3)).thenReturn(Optional.of(30));
        when(queries.heldBy(30)).thenReturn(List.of());
        assertThat(service.myAssets(EMP)).isEmpty();
    }

    // ------------------------------------------------------------------ konum (yalnızca ADMIN)

    private static final AuthenticatedUser ADMIN =
            new AuthenticatedUser(1, "a@itops.local", UserRole.ADMIN, false, true, true, 10);

    @Test
    void onlyAdminCanChangeLocation() {
        assertApi(() -> service.addLocation(IT, 1, new LocationRequest("A Blok", "2", "201", null)),
                HttpStatus.FORBIDDEN, "yalnızca yönetici");
        verifyNoInteractions(queries, auditLogService);
    }

    @Test
    void retiredAssetLocationCannotChange() {
        given(12, AssetStatus.RETIRED);
        assertApi(() -> service.addLocation(ADMIN, 12, new LocationRequest("A Blok", null, null, null)),
                HttpStatus.CONFLICT, "Emekliye");
    }

    @Test
    void adminLocationChangeIsAuditedWithPreviousLocation() {
        given(13, AssetStatus.AVAILABLE);
        when(queries.currentLocation(13)).thenReturn(Optional.empty());
        when(queries.insertLocation(13, "A Blok", "2", null, 10, null)).thenReturn(55);
        service.addLocation(ADMIN, 13, new LocationRequest(" A Blok ", "2", " ", null));
        verify(auditLogService).record(eq(1), eq(AuditAction.UPDATE), eq("asset_location_history"), eq(55),
                isNull(), argThat(m -> "A Blok".equals(m.get("building")) && m.get("room") == null));
    }

    // ------------------------------------------------------------------ teknik özellik

    private static SpecRequest spec(String kind) {
        return new SpecRequest(kind, "i7", 16, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    @Test
    void computerSpecRequiresKind() {
        given(14, AssetStatus.AVAILABLE);
        assertApi(() -> service.updateSpecs(IT, 14, spec(null)), HttpStatus.BAD_REQUEST, "computerKind");
        verify(specs, never()).upsert(any(), any(), any());
    }

    @Test
    void specUpsertIsAudited() {
        given(15, AssetStatus.AVAILABLE);
        when(specs.find(15, SpecType.COMPUTER)).thenReturn(Map.of(), Map.of("computerKind", "LAPTOP"));
        service.updateSpecs(IT, 15, spec("LAPTOP"));
        verify(specs).upsert(eq(15), eq(SpecType.COMPUTER), any());
        verify(auditLogService).record(eq(2), eq(AuditAction.CREATE), eq("computer_specs"), eq(15), isNull(), any());
    }
}
