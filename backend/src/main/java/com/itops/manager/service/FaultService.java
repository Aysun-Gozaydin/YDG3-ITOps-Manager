package com.itops.manager.service;

import com.itops.manager.dto.MaintenanceDtos.FaultCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.FaultItem;
import com.itops.manager.dto.MaintenanceDtos.FaultUpdateRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.FaultRecord;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.FaultRecordRepository;
import com.itops.manager.repository.query.MaintenanceQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.itops.manager.service.MaintenanceSupport.requireAsset;

/**
 * Arıza kayıtları (ADMIN + IT_STAFF). Talepten ayrıdır: bir cihaza bağlıdır, isteğe bağlı olarak bir talebe bağlanır
 * (bağlı talep aynı cihaza ait olmalıdır: bileşik FK). Arıza kaydı cihazı otomatik FAULTY yapmaz.
 *
 * DB'nin zorladıkları: kapanışta (RESOLVED / UNRESOLVED) resolved_at ve sonuç notunun dolu olması (CHECK).
 * Service'in yaptıkları: resolved_at'i kapanışta doldurmak (trigger yok), kapanmış arızanın değişmemesi
 * (yalnızca Service kuralı), audit log.
 */
@Service
public class FaultService {

    private static final String ENTITY_TYPE = "fault_records";

    private final FaultRecordRepository faultRepo;
    private final AssetRepository assetRepository;
    private final MaintenanceQueryRepository queries;
    private final ActorResolver actors;
    private final AuditLogService audit;
    private final Clock clock;

    public FaultService(FaultRecordRepository faultRepo, AssetRepository assetRepository, MaintenanceQueryRepository queries,
                        ActorResolver actors, AuditLogService audit, Clock clock) {
        this.faultRepo = faultRepo;
        this.assetRepository = assetRepository;
        this.queries = queries;
        this.actors = actors;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<FaultItem> listFaults(String status, Boolean open, Integer assetId, String severity, String q,
                                              Pageable pageable) {
        return queries.faults(status, open, assetId, severity, q, pageable);
    }

    @Transactional(readOnly = true)
    public FaultItem getFault(Integer id) {
        return queries.fault(id).orElseThrow(() -> ApiException.notFound("Arıza kaydı bulunamadı: " + id));
    }

    /** Yeni arıza OPEN durumunda açılır; kaydı açan kişi (reported_by) giriş yapan kullanıcıdır. */
    @Transactional
    public FaultItem createFault(AuthenticatedUser caller, FaultCreateRequest r) {
        requireAsset(assetRepository, r.assetId());
        FaultRecord f = new FaultRecord();
        f.setAssetId(r.assetId());
        f.setTicketId(r.ticketId());
        f.setReportedById(actors.employeeId(caller));
        if (r.faultType() != null) {
            f.setFaultType(r.faultType());
        }
        if (r.severity() != null) {
            f.setSeverity(r.severity());
        }
        f.setDescription(r.description().trim());
        f.setCause(UserService.blankToNull(r.cause()));
        faultRepo.saveAndFlush(f);
        audit.record(caller.userId(), AuditAction.CREATE, ENTITY_TYPE, f.getFaultId(), null, snapshot(f));
        return getFault(f.getFaultId());
    }

    /** Tespit / yapılan işlem / sonuç. Kapanmış (RESOLVED/UNRESOLVED) arıza değiştirilemez. */
    @Transactional
    public FaultItem updateFault(AuthenticatedUser caller, Integer id, FaultUpdateRequest r) {
        FaultRecord f = faultRepo.findById(id).orElseThrow(() -> ApiException.notFound("Arıza kaydı bulunamadı: " + id));
        if (isClosed(f.getStatus())) {
            throw ApiException.conflict("Kapatılmış arıza kaydı değiştirilemez");
        }
        Map<String, Object> before = snapshot(f);
        String note = UserService.blankToNull(r.resolutionNote());
        if (isClosed(r.status())) {
            if (note == null) {
                throw ApiException.badRequest("Arıza kapatılırken sonuç açıklaması zorunludur");
            }
            f.setResolvedAt(OffsetDateTime.now(clock));
        }
        f.setStatus(r.status());
        if (r.severity() != null) {
            f.setSeverity(r.severity());
        }
        f.setCause(UserService.blankToNull(r.cause()));
        f.setActionTaken(UserService.blankToNull(r.actionTaken()));
        f.setResolutionNote(note);
        Map<String, Object> after = snapshot(f);
        if (!after.equals(before)) {
            faultRepo.flush();
            // Durum değiştiyse STATUS_CHANGE, yalnızca açıklamalar değiştiyse UPDATE
            AuditAction action = before.get("status").equals(after.get("status")) ? AuditAction.UPDATE : AuditAction.STATUS_CHANGE;
            audit.record(caller.userId(), action, ENTITY_TYPE, id, before, after);
        }
        return getFault(id);
    }

    private static boolean isClosed(String status) {
        return "RESOLVED".equals(status) || "UNRESOLVED".equals(status);
    }

    /** Audit log için değiştirilebilir alanların görüntüsü. */
    private static Map<String, Object> snapshot(FaultRecord f) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("assetId", f.getAssetId());
        v.put("ticketId", f.getTicketId());
        v.put("faultType", f.getFaultType());
        v.put("severity", f.getSeverity());
        v.put("status", f.getStatus());
        v.put("cause", f.getCause());
        v.put("actionTaken", f.getActionTaken());
        v.put("resolutionNote", f.getResolutionNote());
        return v;
    }
}
