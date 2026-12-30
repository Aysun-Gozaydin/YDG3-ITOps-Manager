package com.itops.manager.service;

import com.itops.manager.dto.AssetDtos.AssetCreateRequest;
import com.itops.manager.dto.AssetDtos.AssetDetail;
import com.itops.manager.dto.AssetDtos.AssetListItem;
import com.itops.manager.dto.AssetDtos.AssetUpdateRequest;
import com.itops.manager.dto.AssetDtos.LocationItem;
import com.itops.manager.dto.AssetDtos.LocationRequest;
import com.itops.manager.dto.AssetDtos.SpecRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.Asset;
import com.itops.manager.entity.AssetCategory;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.Department;
import com.itops.manager.entity.SpecType;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetCategoryRepository;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.PurchaseRepository;
import com.itops.manager.repository.query.AssetQueryRepository;
import com.itops.manager.repository.query.AssetSpecRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.itops.manager.service.AssetSnapshots.jsonSafe;
import static com.itops.manager.service.AssetValidation.DUPLICATE_SERIAL;
import static com.itops.manager.service.AssetValidation.DUPLICATE_TAG;
import static com.itops.manager.service.AssetValidation.hasSpecValues;
import static com.itops.manager.service.AssetValidation.validateSpecs;
import static com.itops.manager.service.AssetValidation.validateWarranty;

/**
 * Cihaz (envanter kartı) yönetimi.
 *  - Liste, oluşturma, güncelleme, teknik özellik, elle durum: ADMIN + IT_STAFF (SecurityConfig).
 *  - Konum ekleme: YALNIZCA ADMIN (SecurityConfig + burada ikinci kontrol).
 *  - Tek kayıt ve "cihazlarım": EMPLOYEE yalnızca şu an kendisine zimmetli cihazı görür, fiyatsız.
 *  - Fiziksel silme yoktur (trg_assets_no_delete); cihaz RETIRED yapılır.
 *  - Oluşturma, güncelleme, teknik özellik, konum ve elle durum değişikliği audit_logs'a yazılır.
 *
 * Durum kuralları: ASSIGNED / IN_MAINTENANCE sistem durumlarıdır (trigger'lar atar), elle seçilemez;
 * zimmetli/bakımdaki cihazın durumu elle değişmez; RETIRED sonludur. Son bekçi DB'dir
 * (fn_assets_guard, fn_check_asset_consistency); burada önce kontrol edilip anlamlı mesaj verilir.
 *
 * Yalnızca Service'in zorladığı kurallar (DB zorlamaz): pasif departman ortak cihaz sahibi yapılamaz;
 * kategori oluşturmadan sonra değiştirilemez; teknik özelliğin zorunlu alanı (tür) kontrol edilir.
 *
 * Yardımcı sınıflar: AssetValidation (doğrulama kuralları), AssetSnapshots (audit görüntüleri).
 */
@Service
public class AssetService {

    static final String ENTITY_TYPE = "assets";

    private final AssetRepository assetRepository;
    private final AssetCategoryRepository categoryRepository;
    private final DepartmentRepository departmentRepository;
    private final PurchaseRepository purchaseRepository;
    private final AssetQueryRepository queries;
    private final AssetSpecRepository specs;
    private final ActorResolver actors;
    private final AuditLogService auditLogService;

    public AssetService(AssetRepository assetRepository, AssetCategoryRepository categoryRepository,
                        DepartmentRepository departmentRepository, PurchaseRepository purchaseRepository,
                        AssetQueryRepository queries, AssetSpecRepository specs, ActorResolver actors,
                        AuditLogService auditLogService) {
        this.assetRepository = assetRepository;
        this.categoryRepository = categoryRepository;
        this.departmentRepository = departmentRepository;
        this.purchaseRepository = purchaseRepository;
        this.queries = queries;
        this.specs = specs;
        this.actors = actors;
        this.auditLogService = auditLogService;
    }

    // ------------------------------------------------------------------ okuma

    @Transactional(readOnly = true)
    public PageResponse<AssetListItem> list(AssetStatus status, Integer categoryId, Integer departmentId,
                                            Integer holderId, String q, Pageable pageable) {
        return queries.search(status, categoryId, departmentId, holderId, q, pageable);
    }

    /** Satır bazlı görünürlük: EMPLOYEE yalnızca şu an kendisine zimmetli cihazı görür (fiyatsız). */
    @Transactional(readOnly = true)
    public AssetDetail get(AuthenticatedUser caller, Integer assetId) {
        if (caller.isEmployee()) {
            Integer own = actors.employeeId(caller);
            if (!assetRepository.isActivelyAssignedTo(assetId, own)) {
                throw ApiException.forbidden("Yalnızca size zimmetli cihazları görebilirsiniz");
            }
            return detail(assetId).forEmployee();
        }
        return detail(assetId);
    }

    /** Çağıranın şu an zimmetinde olan cihazlar (her rol kendi listesini görür). */
    @Transactional(readOnly = true)
    public List<AssetListItem> myAssets(AuthenticatedUser caller) {
        return queries.heldBy(actors.employeeId(caller));
    }

    // ------------------------------------------------------------------ oluşturma / güncelleme

    /** Yeni cihaz: doğrula -> alanları doldur -> kaydet -> (varsa) teknik özellik -> audit log. Durum AVAILABLE başlar. */
    @Transactional
    public AssetDetail create(AuthenticatedUser caller, AssetCreateRequest request) {
        AssetCategory category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> ApiException.badRequest("Kategori bulunamadı: " + request.categoryId()));
        String tag = request.assetTag().trim();
        String serial = UserService.blankToNull(request.serialNumber());
        if (assetRepository.existsByAssetTag(tag)) {
            throw ApiException.conflict(DUPLICATE_TAG);
        }
        if (serial != null && assetRepository.existsBySerialNumber(serial)) {
            throw ApiException.conflict(DUPLICATE_SERIAL);
        }
        validateWarranty(request.warrantyStartDate(), request.warrantyEndDate());
        validatePurchase(request.purchaseId());
        validateSpecs(category.getSpecType(), request.specs());

        Asset asset = new Asset();
        asset.setCategory(category);
        asset.setDepartment(request.departmentId() == null ? null : loadActiveDepartment(request.departmentId()));
        applyEditableFields(asset, tag, serial, request.purchaseId(), request.brand(), request.model(),
                request.purchasePrice(), request.warrantyStartDate(), request.warrantyEndDate(), request.notes());
        if (request.physicalCondition() != null) {
            asset.setPhysicalCondition(request.physicalCondition());   // verilmezse DB varsayılanı: GOOD
        }
        asset.setStatus(AssetStatus.AVAILABLE);
        assetRepository.saveAndFlush(asset);

        Map<String, Object> created = AssetSnapshots.of(asset);
        if (hasSpecValues(request.specs())) {
            specs.upsert(asset.getAssetId(), asset.getSpecType(), request.specs());
            created.put("specs", jsonSafe(specs.find(asset.getAssetId(), asset.getSpecType())));
        }
        auditLogService.record(caller.userId(), AuditAction.CREATE, ENTITY_TYPE, asset.getAssetId(), null, created);
        return detail(asset.getAssetId());
    }

    /**
     * Cihaz güncelleme. Kategori ve durum burada değişmez (durumu zimmet/bakım/elle durum işlemleri yönetir).
     * specs gönderilirse aynı transaction'da güncellenir. Hiçbir alan değişmediyse audit kaydı yazılmaz.
     */
    @Transactional
    public AssetDetail update(AuthenticatedUser caller, Integer assetId, AssetUpdateRequest request) {
        Asset asset = load(assetId);
        Map<String, Object> before = AssetSnapshots.of(asset);

        String tag = request.assetTag().trim();
        String serial = UserService.blankToNull(request.serialNumber());
        if (!tag.equals(asset.getAssetTag()) && assetRepository.existsByAssetTagAndAssetIdNot(tag, assetId)) {
            throw ApiException.conflict(DUPLICATE_TAG);
        }
        if (serial != null && assetRepository.existsBySerialNumberAndAssetIdNot(serial, assetId)) {
            throw ApiException.conflict(DUPLICATE_SERIAL);
        }
        validateWarranty(request.warrantyStartDate(), request.warrantyEndDate());
        validatePurchase(request.purchaseId());
        validateSpecs(asset.getSpecType(), request.specs());

        changeSharedDepartment(asset, request.departmentId());
        applyEditableFields(asset, tag, serial, request.purchaseId(), request.brand(), request.model(),
                request.purchasePrice(), request.warrantyStartDate(), request.warrantyEndDate(), request.notes());
        asset.setPhysicalCondition(request.physicalCondition());
        assetRepository.flush();   // olası DB hatası bu metotta oluşsun (anlamlı mesaja çevrilebilsin)

        Map<String, Object> after = AssetSnapshots.of(asset);
        if (hasSpecValues(request.specs())) {
            before.put("specs", jsonSafe(specs.find(assetId, asset.getSpecType())));
            specs.upsert(assetId, asset.getSpecType(), request.specs());
            after.put("specs", jsonSafe(specs.find(assetId, asset.getSpecType())));
        }
        if (!after.equals(before)) {
            auditLogService.record(caller.userId(), AuditAction.UPDATE, ENTITY_TYPE, assetId, before, after);
        }
        return detail(assetId);
    }

    /** PUT /assets/{id}/specs: yalnızca teknik özellik (ilk kez yazılıyorsa audit CREATE, değilse UPDATE). */
    @Transactional
    public AssetDetail updateSpecs(AuthenticatedUser caller, Integer assetId, SpecRequest request) {
        Asset asset = load(assetId);
        if (asset.getSpecType() == SpecType.NONE) {
            throw ApiException.badRequest("Bu cihazın kategorisi teknik özellik taşımaz");
        }
        validateSpecs(asset.getSpecType(), request);
        Map<String, Object> before = specs.find(assetId, asset.getSpecType());
        specs.upsert(assetId, asset.getSpecType(), request);
        Map<String, Object> after = specs.find(assetId, asset.getSpecType());
        if (!after.equals(before)) {
            auditLogService.record(caller.userId(), before.isEmpty() ? AuditAction.CREATE : AuditAction.UPDATE,
                    AssetSpecRepository.table(asset.getSpecType()), assetId,
                    before.isEmpty() ? null : jsonSafe(before), jsonSafe(after));
        }
        return detail(assetId);
    }

    // ------------------------------------------------------------------ elle durum değişikliği

    /** Elle durum değişikliği (yalnızca AVAILABLE / FAULTY / RETIRED). Audit log'a STATUS_CHANGE yazılır. */
    @Transactional
    public AssetDetail changeStatus(AuthenticatedUser caller, Integer assetId, AssetStatus target) {
        if (!target.isManuallySelectable()) {
            throw ApiException.badRequest(
                    "ASSIGNED ve IN_MAINTENANCE durumları zimmet ve bakım işlemleriyle otomatik atanır; elle seçilemez");
        }
        Asset asset = load(assetId);
        AssetStatus current = asset.getStatus();
        if (current == target) {
            return detail(assetId);
        }
        ensureManuallyChangeable(current);
        asset.setStatus(target);
        assetRepository.flush();   // fn_assets_guard burada çalışır

        auditLogService.record(caller.userId(), AuditAction.STATUS_CHANGE, ENTITY_TYPE, assetId,
                Map.of("status", current.name()), Map.of("status", target.name()));
        return detail(assetId);
    }

    /** Emekli, zimmetli veya bakımdaki cihazın durumu elle değişmez (bunları kendi işlemleri değiştirir). */
    private static void ensureManuallyChangeable(AssetStatus current) {
        switch (current) {
            case RETIRED -> throw ApiException.conflict("Emekliye ayrılmış (RETIRED) cihazın durumu değiştirilemez");
            case ASSIGNED -> throw ApiException.conflict("Zimmetli cihazın durumu elle değiştirilemez; önce iade alınmalı");
            case IN_MAINTENANCE -> throw ApiException.conflict(
                    "Bakımdaki cihazın durumu elle değiştirilemez; bakım kaydı kapatılınca değişir");
            default -> { }
        }
    }

    // ------------------------------------------------------------------ konum

    @Transactional(readOnly = true)
    public List<LocationItem> locations(Integer assetId) {
        load(assetId);
        return queries.locations(assetId);
    }

    /**
     * Yeni konum (bina/kat/oda). YALNIZCA ADMIN. Önceki konum trigger ile kapanır (valid_to).
     * Emekli cihazın konumu değiştirilmez (yalnızca Service kuralı).
     */
    @Transactional
    public List<LocationItem> addLocation(AuthenticatedUser caller, Integer assetId, LocationRequest request) {
        if (!caller.isAdmin()) {
            throw ApiException.forbidden("Cihaz konumunu yalnızca yönetici (ADMIN) değiştirebilir");
        }
        Asset asset = load(assetId);
        if (asset.getStatus() == AssetStatus.RETIRED) {
            throw ApiException.conflict("Emekliye ayrılmış cihazın konumu değiştirilemez");
        }
        LocationItem previous = queries.currentLocation(assetId).orElseThrow();
        String building = request.building().trim();
        String floor = UserService.blankToNull(request.floor());
        String room = UserService.blankToNull(request.room());
        int locationId = queries.insertLocation(assetId, building, floor, room, actors.employeeId(caller),
                UserService.blankToNull(request.note()));

        auditLogService.record(caller.userId(), AuditAction.UPDATE, "asset_location_history", locationId,
                AssetSnapshots.previousLocation(previous), AssetSnapshots.location(assetId, building, floor, room));
        return queries.locations(assetId);
    }

    // ------------------------------------------------------------------ yardımcılar

    /** create ve update'in ortak alanları (etiket, seri no, satın alma, marka/model, fiyat, garanti, not). */
    private static void applyEditableFields(Asset asset, String tag, String serial, Integer purchaseId, String brand,
                                            String model, BigDecimal price, LocalDate warrantyStart,
                                            LocalDate warrantyEnd, String notes) {
        asset.setAssetTag(tag);
        asset.setSerialNumber(serial);
        asset.setPurchaseId(purchaseId);
        asset.setBrand(brand.trim());
        asset.setModel(model.trim());
        asset.setPurchasePrice(price);
        asset.setWarrantyStartDate(warrantyStart);
        asset.setWarrantyEndDate(warrantyEnd);
        asset.setNotes(UserService.blankToNull(notes));
    }

    /**
     * Ortak kullanım departmanını değiştirir. null = kişisel/depo cihazı.
     * Zimmetli cihaz ortak kullanıma verilemez (DB'de değişmez I5 de bunu korur; burada anlamlı mesaj için).
     */
    private void changeSharedDepartment(Asset asset, Integer departmentId) {
        Integer current = asset.getDepartment() == null ? null : asset.getDepartment().getDepartmentId();
        if (departmentId == null) {
            asset.setDepartment(null);
        } else if (!departmentId.equals(current)) {
            if (assetRepository.hasActiveAssignment(asset.getAssetId())) {
                throw ApiException.conflict("Zimmetli cihaz ortak kullanıma (departmana) verilemez; önce iade alınmalı");
            }
            asset.setDepartment(loadActiveDepartment(departmentId));
        }
    }

    /** Detay DTO'su: tek SQL sorgusu (konum, zimmet, satın alma, maliyet) + teknik özellik satırı. */
    private AssetDetail detail(Integer assetId) {
        Asset asset = load(assetId);
        return queries.detail(assetId, jsonSafe(specs.find(assetId, asset.getSpecType())))
                .orElseThrow(() -> ApiException.notFound("Cihaz bulunamadı: " + assetId));
    }

    private Asset load(Integer assetId) {
        return assetRepository.findByIdWithDetails(assetId)
                .orElseThrow(() -> ApiException.notFound("Cihaz bulunamadı: " + assetId));
    }

    private Department loadActiveDepartment(Integer departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> ApiException.badRequest("Departman bulunamadı: " + departmentId));
        if (!department.isActive()) {
            throw ApiException.conflict("Pasif departman ortak cihaz sahibi yapılamaz");
        }
        return department;
    }

    private void validatePurchase(Integer purchaseId) {
        if (purchaseId != null && !purchaseRepository.existsById(purchaseId)) {
            throw ApiException.badRequest("Satın alma kaydı bulunamadı: " + purchaseId);
        }
    }
}
