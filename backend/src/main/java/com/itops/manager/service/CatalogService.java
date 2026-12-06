package com.itops.manager.service;

import com.itops.manager.dto.CatalogDtos.CategoryItem;
import com.itops.manager.dto.CatalogDtos.CategoryRequest;
import com.itops.manager.dto.CatalogDtos.PurchaseDetail;
import com.itops.manager.dto.CatalogDtos.PurchaseItem;
import com.itops.manager.dto.CatalogDtos.PurchaseRequest;
import com.itops.manager.dto.CatalogDtos.SupplierItem;
import com.itops.manager.dto.CatalogDtos.SupplierRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AssetCategory;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.Purchase;
import com.itops.manager.entity.Supplier;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetCategoryRepository;
import com.itops.manager.repository.PurchaseRepository;
import com.itops.manager.repository.SupplierRepository;
import com.itops.manager.repository.query.CatalogQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cihaz kategorileri, tedarikçiler ve satın almalar.
 *  - Kategori: okuma tüm roller; oluşturma/güncelleme ADMIN + IT_STAFF.
 *    Kategoride cihaz varken spec_type değiştirilemez (assets bileşik FK'si de engeller).
 *  - Tedarikçi / satın alma: okuma ADMIN + IT_STAFF; yazma yalnızca ADMIN (SecurityConfig).
 * Ad tekilliği DB ile aynı: büyük/küçük harfe duyarlı (uq_*_name).
 * Yazma işlemleri audit_logs'a yazılır.
 */
@Service
public class CatalogService {

    private final AssetCategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final CatalogQueryRepository queries;
    private final ActorResolver actors;
    private final AuditLogService audit;

    public CatalogService(AssetCategoryRepository categoryRepository, SupplierRepository supplierRepository,
                          PurchaseRepository purchaseRepository, CatalogQueryRepository queries,
                          ActorResolver actors, AuditLogService audit) {
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.purchaseRepository = purchaseRepository;
        this.queries = queries;
        this.actors = actors;
        this.audit = audit;
    }

    // ------------------------------------------------------------ kategoriler

    @Transactional(readOnly = true)
    public List<CategoryItem> categories() {
        return queries.categories();
    }

    @Transactional
    public CategoryItem createCategory(AuthenticatedUser caller, CategoryRequest r) {
        if (categoryRepository.existsByName(r.name().trim())) {
            throw ApiException.conflict("Bu isimde bir kategori zaten var");
        }
        AssetCategory c = new AssetCategory();
        c.setName(r.name().trim());
        c.setSpecType(r.specType());
        c.setMaintenanceIntervalDays(r.maintenanceIntervalDays());
        categoryRepository.saveAndFlush(c);
        audit.record(caller.userId(), AuditAction.CREATE, "asset_categories", c.getCategoryId(), null, category(c));
        return find(c.getCategoryId());
    }

    @Transactional
    public CategoryItem updateCategory(AuthenticatedUser caller, Integer id, CategoryRequest r) {
        AssetCategory c = categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Kategori bulunamadı: " + id));
        if (categoryRepository.existsByNameAndCategoryIdNot(r.name().trim(), id)) {
            throw ApiException.conflict("Bu isimde bir kategori zaten var");
        }
        Map<String, Object> before = category(c);
        if (c.getSpecType() != r.specType() && queries.assetCountInCategory(id) > 0) {
            throw ApiException.conflict("Kategoride cihaz varken teknik özellik türü değiştirilemez");
        }
        c.setName(r.name().trim());
        c.setSpecType(r.specType());
        c.setMaintenanceIntervalDays(r.maintenanceIntervalDays());
        categoryRepository.flush();
        Map<String, Object> after = category(c);
        if (!after.equals(before)) {
            audit.record(caller.userId(), AuditAction.UPDATE, "asset_categories", id, before, after);
        }
        return find(id);
    }

    private CategoryItem find(Integer id) {
        return queries.categories().stream().filter(c -> c.categoryId().equals(id)).findFirst().orElseThrow();
    }

    private static Map<String, Object> category(AssetCategory c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", c.getName());
        m.put("specType", c.getSpecType().name());
        m.put("maintenanceIntervalDays", c.getMaintenanceIntervalDays());
        return m;
    }

    // ------------------------------------------------------------ tedarikçiler

    @Transactional(readOnly = true)
    public List<SupplierItem> suppliers(String q, Boolean active) {
        return queries.suppliers(q, active);
    }

    @Transactional
    public SupplierItem createSupplier(AuthenticatedUser caller, SupplierRequest r) {
        if (supplierRepository.existsByName(r.name().trim())) {
            throw ApiException.conflict("Bu isimde bir tedarikçi zaten var");
        }
        Supplier s = new Supplier();
        apply(s, r);
        supplierRepository.saveAndFlush(s);
        audit.record(caller.userId(), AuditAction.CREATE, "suppliers", s.getSupplierId(), null, supplier(s));
        return findSupplier(s.getSupplierId());
    }

    @Transactional
    public SupplierItem updateSupplier(AuthenticatedUser caller, Integer id, SupplierRequest r) {
        Supplier s = supplierRepository.findById(id).orElseThrow(() -> ApiException.notFound("Tedarikçi bulunamadı: " + id));
        if (supplierRepository.existsByNameAndSupplierIdNot(r.name().trim(), id)) {
            throw ApiException.conflict("Bu isimde bir tedarikçi zaten var");
        }
        Map<String, Object> before = supplier(s);
        apply(s, r);
        supplierRepository.flush();
        Map<String, Object> after = supplier(s);
        if (!after.equals(before)) {
            audit.record(caller.userId(), before.get("active").equals(after.get("active")) ? AuditAction.UPDATE
                    : AuditAction.STATUS_CHANGE, "suppliers", id, before, after);
        }
        return findSupplier(id);
    }

    private static void apply(Supplier s, SupplierRequest r) {
        s.setName(r.name().trim());
        s.setContactName(UserService.blankToNull(r.contactName()));
        s.setPhone(UserService.blankToNull(r.phone()));
        String email = UserService.blankToNull(r.email());
        s.setEmail(email == null ? null : email.toLowerCase(Locale.ROOT));
        s.setAddress(UserService.blankToNull(r.address()));
        if (r.active() != null) {
            s.setActive(r.active());
        }
    }

    private SupplierItem findSupplier(Integer id) {
        return queries.suppliers(null, null).stream().filter(s -> s.supplierId().equals(id)).findFirst().orElseThrow();
    }

    private static Map<String, Object> supplier(Supplier s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", s.getName());
        m.put("contactName", s.getContactName());
        m.put("phone", s.getPhone());
        m.put("email", s.getEmail());
        m.put("address", s.getAddress());
        m.put("active", s.isActive());
        return m;
    }

    // ------------------------------------------------------------ satın almalar

    @Transactional(readOnly = true)
    public PageResponse<PurchaseItem> purchases(Integer supplierId, String q, Pageable pageable) {
        return queries.purchases(supplierId, q, pageable);
    }

    @Transactional(readOnly = true)
    public PurchaseDetail purchase(Integer id) {
        PurchaseItem p = queries.purchase(id).orElseThrow(() -> ApiException.notFound("Satın alma bulunamadı: " + id));
        return new PurchaseDetail(p, queries.purchaseAssets(id));
    }

    @Transactional
    public PurchaseDetail createPurchase(AuthenticatedUser caller, PurchaseRequest r) {
        Supplier s = supplierRepository.findById(r.supplierId())
                .orElseThrow(() -> ApiException.badRequest("Tedarikçi bulunamadı: " + r.supplierId()));
        if (!s.isActive()) {
            throw ApiException.conflict("Pasif tedarikçiden satın alma kaydı açılamaz");
        }
        String invoice = r.invoiceNumber().trim();
        if (purchaseRepository.existsBySupplierIdAndInvoiceNumber(s.getSupplierId(), invoice)) {
            throw ApiException.conflict("Bu tedarikçiye ait aynı fatura numarası zaten kayıtlı");
        }
        Purchase p = new Purchase();
        p.setSupplierId(s.getSupplierId());
        p.setInvoiceNumber(invoice);
        p.setPurchaseDate(r.purchaseDate());
        p.setNotes(UserService.blankToNull(r.notes()));
        p.setCreatedById(actors.employeeId(caller));
        purchaseRepository.saveAndFlush(p);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("supplierId", p.getSupplierId());
        values.put("invoiceNumber", p.getInvoiceNumber());
        values.put("purchaseDate", p.getPurchaseDate().toString());
        values.put("notes", p.getNotes());
        audit.record(caller.userId(), AuditAction.CREATE, "purchases", p.getPurchaseId(), null, values);
        return purchase(p.getPurchaseId());
    }
}
