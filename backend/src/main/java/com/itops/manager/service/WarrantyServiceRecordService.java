package com.itops.manager.service;

import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceCompleteRequest;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.WarrantyServiceItem;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.WarrantyServiceRecord;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.WarrantyServiceRecordRepository;
import com.itops.manager.repository.query.MaintenanceQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.itops.manager.service.MaintenanceSupport.money;
import static com.itops.manager.service.MaintenanceSupport.requireAsset;

/**
 * Garanti servis kayıtları (ADMIN + IT_STAFF): cihazın garanti kapsamında üreticiye/servise gönderilmesi.
 *
 * DB'nin zorladığı: "garanti kapsamında" işaretli kaydın gönderim tarihi cihazın garanti süresi içinde olmalıdır
 * (fn_warranty_service_guard). Service'in yaptığı: yalnızca SENT durumdaki kayıt sonuçlandırılır (sonuçlanmış
 * kayıt değişmez), audit log.
 */
@Service
public class WarrantyServiceRecordService {

    private static final String ENTITY_TYPE = "warranty_service_records";

    private final WarrantyServiceRecordRepository warrantyRepo;
    private final AssetRepository assetRepository;
    private final MaintenanceQueryRepository queries;
    private final ActorResolver actors;
    private final AuditLogService audit;

    public WarrantyServiceRecordService(WarrantyServiceRecordRepository warrantyRepo, AssetRepository assetRepository,
                                        MaintenanceQueryRepository queries, ActorResolver actors, AuditLogService audit) {
        this.warrantyRepo = warrantyRepo;
        this.assetRepository = assetRepository;
        this.queries = queries;
        this.actors = actors;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<WarrantyServiceItem> listWarrantyServices(String status, Integer assetId, String q, Pageable pageable) {
        return queries.warrantyServices(status, assetId, q, pageable);
    }

    /** Servise gönderim. coveredByWarranty verilmezse "garanti kapsamında" sayılır. */
    @Transactional
    public WarrantyServiceItem createWarrantyService(AuthenticatedUser caller, WarrantyServiceCreateRequest r) {
        requireAsset(assetRepository, r.assetId());
        WarrantyServiceRecord w = new WarrantyServiceRecord();
        w.setAssetId(r.assetId());
        w.setSupplierId(r.supplierId());
        w.setTicketId(r.ticketId());
        w.setSentDate(r.sentDate());
        w.setCoveredByWarranty(r.coveredByWarranty() == null || r.coveredByWarranty());
        w.setCost(r.cost());
        w.setIssueDescription(r.issueDescription().trim());
        w.setCreatedById(actors.employeeId(caller));
        warrantyRepo.saveAndFlush(w);   // fn_warranty_service_guard burada çalışır

        Map<String, Object> created = new LinkedHashMap<>();
        created.put("assetId", w.getAssetId());
        created.put("supplierId", w.getSupplierId());
        created.put("sentDate", w.getSentDate().toString());
        created.put("coveredByWarranty", w.isCoveredByWarranty());
        audit.record(caller.userId(), AuditAction.CREATE, ENTITY_TYPE, w.getWarrantyServiceId(), null, created);
        return warrantyItem(w.getWarrantyServiceId());
    }

    /** Servis sonucu (COMPLETED / REJECTED). Yalnızca SENT durumdaki kayıt sonuçlandırılır (Service kuralı). */
    @Transactional
    public WarrantyServiceItem completeWarrantyService(AuthenticatedUser caller, Integer id, WarrantyServiceCompleteRequest r) {
        WarrantyServiceRecord w = warrantyRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("Garanti servis kaydı bulunamadı: " + id));
        if (!"SENT".equals(w.getStatus())) {
            throw ApiException.conflict("Bu servis kaydı zaten sonuçlandırılmış");
        }
        w.setStatus(r.status());
        w.setReturnedDate(r.returnedDate());
        if (r.cost() != null) {
            w.setCost(r.cost());
        }
        w.setResultNote(UserService.blankToNull(r.resultNote()));
        warrantyRepo.flush();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", r.status());
        result.put("returnedDate", r.returnedDate().toString());
        result.put("cost", money(w.getCost()));
        audit.record(caller.userId(), AuditAction.STATUS_CHANGE, ENTITY_TYPE, id, Map.of("status", "SENT"), result);
        return warrantyItem(id);
    }

    private WarrantyServiceItem warrantyItem(Integer id) {
        return queries.warrantyService(id).orElseThrow(() -> ApiException.notFound("Garanti servis kaydı bulunamadı: " + id));
    }
}
