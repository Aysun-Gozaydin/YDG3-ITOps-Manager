package com.itops.manager.service;

import com.itops.manager.dto.AssignmentDtos.AssignRequest;
import com.itops.manager.dto.AssignmentDtos.AssignmentItem;
import com.itops.manager.dto.AssignmentDtos.ReturnRequest;
import com.itops.manager.dto.AssignmentDtos.TransferRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AssetStatus;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.PhysicalCondition;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.EmployeeRepository;
import com.itops.manager.repository.query.AssignmentQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zimmet / iade / devir / teslim onayı.
 *
 * Is kuralları Java'da TEKRAR YAZILMAZ; veritabanı zorlar:
 *  - yalnızca AVAILABLE ve ortak olmayan cihaz, yalnızca aktif çalışana (fn_assignments_before_insert),
 *  - cihaz başına tek aktif zimmet (uq_assignments_active_asset),
 *  - zimmette cihaz ASSIGNED, iadede AVAILABLE (fn_assignments_after_insert / _after_return),
 *  - DAMAGED iadede hasar açıklaması (ck_assignments_damage_required),
 *  - devir = iade + yeni zimmet tek transaction (fn_transfer_asset).
 * Ihlaller DatabaseErrorMapper ile Turkce mesaja ve doğru HTTP koduna çevrilir.
 *
 * Service'in yaptıkları: kayıt varlığı (404), satır bazlı görünürlük (EMPLOYEE yalnızca kendi zimmeti),
 * aktör (assigned_by_id / returned_by_id = oturumdaki çalışan) ve audit log.
 * Iade sonrası cihaz AVAILABLE kalır; yetkili isterse (markFaulty) aynı transaction'da FAULTY yapılır.
 */
@Service
public class AssignmentService {

    static final String ENTITY_TYPE = "assignments";

    private final AssignmentQueryRepository queries;
    private final AssetRepository assetRepository;
    private final EmployeeRepository employeeRepository;
    private final AssetService assetService;
    private final ActorResolver actors;
    private final AuditLogService audit;

    public AssignmentService(AssignmentQueryRepository queries, AssetRepository assetRepository,
                             EmployeeRepository employeeRepository, AssetService assetService, ActorResolver actors,
                             AuditLogService audit) {
        this.queries = queries;
        this.assetRepository = assetRepository;
        this.employeeRepository = employeeRepository;
        this.assetService = assetService;
        this.actors = actors;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssignmentItem> list(Boolean active, Integer employeeId, Integer assetId, String q, Pageable pageable) {
        return queries.search(active, employeeId, assetId, q, pageable);
    }

    /** "Zimmetlerim": çağıranın aktif + geçmiş zimmetleri (aktifler önce). */
    @Transactional(readOnly = true)
    public List<AssignmentItem> mine(AuthenticatedUser caller) {
        return queries.byEmployee(actors.employeeId(caller));
    }

    @Transactional(readOnly = true)
    public List<AssignmentItem> byAsset(Integer assetId) {
        if (!assetRepository.existsById(assetId)) {
            throw ApiException.notFound("Cihaz bulunamadı: " + assetId);
        }
        return queries.byAsset(assetId);
    }

    /** Çalışan bazlı geçmiş. EMPLOYEE yalnızca kendi kaydını görür. */
    @Transactional(readOnly = true)
    public List<AssignmentItem> byEmployee(AuthenticatedUser caller, Integer employeeId) {
        if (caller.isEmployee() && !employeeId.equals(actors.employeeId(caller))) {
            throw ApiException.forbidden("Yalnızca kendi zimmet geçmişinizi görebilirsiniz");
        }
        if (!employeeRepository.existsById(employeeId)) {
            throw ApiException.notFound("Çalışan bulunamadı: " + employeeId);
        }
        return queries.byEmployee(employeeId);
    }

    @Transactional(readOnly = true)
    public AssignmentItem get(AuthenticatedUser caller, Integer assignmentId) {
        AssignmentItem item = load(assignmentId);
        if (caller.isEmployee() && !item.employeeId().equals(actors.employeeId(caller))) {
            throw ApiException.forbidden("Yalnızca kendi zimmetlerinizi görebilirsiniz");
        }
        return item;
    }

    @Transactional
    public AssignmentItem assign(AuthenticatedUser caller, AssignRequest r) {
        if (!assetRepository.existsById(r.assetId())) {
            throw ApiException.notFound("Cihaz bulunamadı: " + r.assetId());
        }
        if (!employeeRepository.existsById(r.employeeId())) {
            throw ApiException.notFound("Çalışan bulunamadı: " + r.employeeId());
        }
        PhysicalCondition condition = r.deliveryCondition() == null ? PhysicalCondition.GOOD : r.deliveryCondition();
        int id = queries.assign(r.assetId(), r.employeeId(), actors.employeeId(caller), condition,
                UserService.blankToNull(r.notes()));
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("assetId", r.assetId());
        v.put("employeeId", r.employeeId());
        v.put("deliveryCondition", condition.name());
        v.put("notes", UserService.blankToNull(r.notes()));
        audit.record(caller.userId(), AuditAction.ASSIGN, ENTITY_TYPE, id, null, v);
        return load(id);
    }

    @Transactional
    public AssignmentItem returnAsset(AuthenticatedUser caller, Integer assignmentId, ReturnRequest r) {
        AssignmentItem before = load(assignmentId);
        String damage = UserService.blankToNull(r.damageDescription());
        queries.returnAsset(assignmentId, actors.employeeId(caller), r.returnCondition(), damage);

        Map<String, Object> v = new LinkedHashMap<>();
        v.put("assetId", before.assetId());
        v.put("employeeId", before.employeeId());
        v.put("returnType", "RETURN");
        v.put("returnCondition", r.returnCondition().name());
        v.put("damageDescription", damage);
        audit.record(caller.userId(), AuditAction.RETURN, ENTITY_TYPE, assignmentId,
                Map.of("returnedAt", "null"), v);

        // Sistem kuralı: iade sonrası cihaz AVAILABLE. Yetkili isterse ayrıca FAULTY yapar (ayrı audit kaydı).
        if (Boolean.TRUE.equals(r.markFaulty())
                && assetRepository.findStatus(before.assetId()) == AssetStatus.AVAILABLE) {
            assetService.changeStatus(caller, before.assetId(), AssetStatus.FAULTY);
        }
        return load(assignmentId);
    }

    /** Devir: eski zimmet TRANSFER ile kapanır, yeni zimmet açılır (fn_transfer_asset, tek transaction). */
    @Transactional
    public AssignmentItem transfer(AuthenticatedUser caller, Integer assignmentId, TransferRequest r) {
        AssignmentItem old = load(assignmentId);
        if (old.returnedAt() != null) {
            throw ApiException.conflict("Bu zimmet zaten iade edilmiş; devredilemez");
        }
        if (old.employeeId().equals(r.newEmployeeId())) {
            throw ApiException.badRequest("Cihaz zaten bu çalışanda");
        }
        if (!employeeRepository.existsById(r.newEmployeeId())) {
            throw ApiException.notFound("Çalışan bulunamadı: " + r.newEmployeeId());
        }
        PhysicalCondition condition = r.condition() == null ? PhysicalCondition.GOOD : r.condition();
        int newId = queries.transfer(old.assetId(), r.newEmployeeId(), actors.employeeId(caller), condition,
                UserService.blankToNull(r.damageDescription()));

        Map<String, Object> v = new LinkedHashMap<>();
        v.put("type", "TRANSFER");
        v.put("assetId", old.assetId());
        v.put("fromAssignmentId", assignmentId);
        v.put("fromEmployeeId", old.employeeId());
        v.put("toEmployeeId", r.newEmployeeId());
        v.put("condition", condition.name());
        audit.record(caller.userId(), AuditAction.ASSIGN, ENTITY_TYPE, newId, null, v);
        return load(newId);
    }

    /** Çalışan, kendisine teslim edilen cihazı onaylar (acknowledged_at). Yalnızca kendi aktif zimmeti. */
    @Transactional
    public AssignmentItem acknowledge(AuthenticatedUser caller, Integer assignmentId) {
        AssignmentItem item = load(assignmentId);
        Integer own = actors.employeeId(caller);
        if (!item.employeeId().equals(own)) {
            throw ApiException.forbidden("Yalnızca size teslim edilen cihazı onaylayabilirsiniz");
        }
        if (item.returnedAt() != null) {
            throw ApiException.conflict("İade edilmiş zimmet onaylanamaz");
        }
        if (item.acknowledgedAt() != null) {
            return item;   // zaten onaylı: idempotent
        }
        queries.acknowledge(assignmentId, own);
        audit.record(caller.userId(), AuditAction.UPDATE, ENTITY_TYPE, assignmentId,
                Map.of("acknowledgedAt", "null"), Map.of("acknowledged", true));
        return load(assignmentId);
    }

    private AssignmentItem load(Integer assignmentId) {
        return queries.find(assignmentId).orElseThrow(() -> ApiException.notFound("Zimmet bulunamadı: " + assignmentId));
    }
}
