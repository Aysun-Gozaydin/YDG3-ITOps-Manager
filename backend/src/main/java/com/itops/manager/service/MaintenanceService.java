package com.itops.manager.service;

import com.itops.manager.dto.MaintenanceDtos.MaintenanceCreateRequest;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceDetail;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceItem;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceStatusRequest;
import com.itops.manager.dto.MaintenanceDtos.MaintenanceUpdateRequest;
import com.itops.manager.dto.PageResponse;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.MaintenanceRecord;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.MaintenanceRecordRepository;
import com.itops.manager.repository.query.MaintenanceQueryRepository;
import com.itops.manager.repository.query.MaintenanceQueryRepository.MaintenanceFilter;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.itops.manager.service.MaintenanceSupport.money;
import static com.itops.manager.service.MaintenanceSupport.requireAsset;

/**
 * Bakım kayıtları (ADMIN + IT_STAFF). Arıza: FaultService, garanti servis: WarrantyServiceRecordService.
 *
 * DB'nin zorladıkları (Java'da tekrar yok): bakım durum geçişleri ve kapanmış kaydın değişmemesi,
 * atananın aktif IT_STAFF olması, emekli cihazda bakım başlatmama, started/completed tarihleri,
 * cihazın IN_MAINTENANCE <-> ASSIGNED/AVAILABLE senkronu, cihaz başına tek açık bakım, bakım durum geçmişi,
 * bağlı talep/arızanın aynı cihaza ait olması (bileşik FK). Hepsi fn_maintenance_* trigger'larındadır.
 *
 * Service'in yaptıkları: aktör alanı (updated_by_id), audit log.
 */
@Service
public class MaintenanceService {

    private static final String ENTITY_TYPE = "maintenance_records";

    private final MaintenanceRecordRepository maintenanceRepo;
    private final AssetRepository assetRepository;
    private final MaintenanceQueryRepository queries;
    private final ActorResolver actors;
    private final AuditLogService audit;

    public MaintenanceService(MaintenanceRecordRepository maintenanceRepo, AssetRepository assetRepository,
                              MaintenanceQueryRepository queries, ActorResolver actors, AuditLogService audit) {
        this.maintenanceRepo = maintenanceRepo;
        this.assetRepository = assetRepository;
        this.queries = queries;
        this.actors = actors;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceItem> listMaintenance(MaintenanceFilter f, Pageable pageable) {
        return queries.maintenance(f, pageable);
    }

    @Transactional(readOnly = true)
    public MaintenanceDetail getMaintenance(Integer id) {
        return maintenanceDetail(id);
    }

    /** Yeni bakım PLANNED durumunda açılır; ilk durum geçmişi satırını trigger yazar. */
    @Transactional
    public MaintenanceDetail createMaintenance(AuthenticatedUser caller, MaintenanceCreateRequest r) {
        requireAsset(assetRepository, r.assetId());
        MaintenanceRecord m = new MaintenanceRecord();
        m.setAssetId(r.assetId());
        m.setMaintenanceType(r.maintenanceType());
        m.setScheduledDate(r.scheduledDate());
        m.setAssignedToId(r.assignedToId());
        m.setTicketId(r.ticketId());
        m.setFaultId(r.faultId());
        m.setServiceProvider(UserService.blankToNull(r.serviceProvider()));
        m.setDescription(UserService.blankToNull(r.description()));
        m.setUpdatedById(actors.employeeId(caller));
        maintenanceRepo.saveAndFlush(m);
        audit.record(caller.userId(), AuditAction.CREATE, ENTITY_TYPE, m.getMaintenanceId(), null, snapshot(m));
        return maintenanceDetail(m.getMaintenanceId());
    }

    /** Plan/maliyet/yapılan işlem güncellemesi. Hiçbir alan değişmediyse kayıt ve audit yazılmaz. */
    @Transactional
    public MaintenanceDetail updateMaintenance(AuthenticatedUser caller, Integer id, MaintenanceUpdateRequest r) {
        MaintenanceRecord m = loadMaintenance(id);
        Map<String, Object> before = snapshot(m);
        m.setScheduledDate(r.scheduledDate());
        m.setAssignedToId(r.assignedToId());
        m.setCost(r.cost());
        m.setCoveredByWarranty(r.coveredByWarranty());
        m.setServiceProvider(UserService.blankToNull(r.serviceProvider()));
        m.setDescription(UserService.blankToNull(r.description()));
        m.setPartsReplaced(UserService.blankToNull(r.partsReplaced()));
        Map<String, Object> after = snapshot(m);
        if (!after.equals(before)) {
            m.setUpdatedById(actors.employeeId(caller));
            maintenanceRepo.flush();   // fn_maintenance_guard: kapanmış kayıt / IT_STAFF kontrolü
            audit.record(caller.userId(), AuditAction.UPDATE, ENTITY_TYPE, id, before, after);
        }
        return maintenanceDetail(id);
    }

    /**
     * Durum değişikliği. Geçerli geçişleri DB denetler:
     * PLANNED -> IN_PROGRESS | CANCELLED, IN_PROGRESS -> WAITING | COMPLETED | CANCELLED,
     * WAITING -> IN_PROGRESS | COMPLETED | CANCELLED. Cihaz durumu da trigger ile senkronlanır.
     */
    @Transactional
    public MaintenanceDetail changeMaintenanceStatus(AuthenticatedUser caller, Integer id, MaintenanceStatusRequest r) {
        MaintenanceRecord m = loadMaintenance(id);
        String from = m.getStatus();
        if (from.equals(r.status())) {
            return maintenanceDetail(id);
        }
        m.setStatus(r.status());
        m.setUpdatedById(actors.employeeId(caller));
        maintenanceRepo.flush();
        audit.record(caller.userId(), AuditAction.STATUS_CHANGE, ENTITY_TYPE, id,
                Map.of("status", from), Map.of("status", r.status()));
        return maintenanceDetail(id);
    }

    /** Detay: bakım satırı + durum geçmişi (maintenance_status_history). */
    private MaintenanceDetail maintenanceDetail(Integer id) {
        MaintenanceItem item = queries.maintenance(id).orElseThrow(() -> ApiException.notFound("Bakım kaydı bulunamadı: " + id));
        return new MaintenanceDetail(item, queries.maintenanceHistory(id));
    }

    private MaintenanceRecord loadMaintenance(Integer id) {
        return maintenanceRepo.findById(id).orElseThrow(() -> ApiException.notFound("Bakım kaydı bulunamadı: " + id));
    }

    /** Audit log için değiştirilebilir alanların görüntüsü. */
    private static Map<String, Object> snapshot(MaintenanceRecord m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("assetId", m.getAssetId());
        v.put("maintenanceType", m.getMaintenanceType());
        v.put("status", m.getStatus());
        v.put("scheduledDate", m.getScheduledDate() == null ? null : m.getScheduledDate().toString());
        v.put("assignedToId", m.getAssignedToId());
        v.put("cost", money(m.getCost()));
        v.put("coveredByWarranty", m.isCoveredByWarranty());
        v.put("serviceProvider", m.getServiceProvider());
        v.put("description", m.getDescription());
        v.put("partsReplaced", m.getPartsReplaced());
        return v;
    }
}
