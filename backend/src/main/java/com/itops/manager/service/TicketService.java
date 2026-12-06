package com.itops.manager.service;

import com.itops.manager.dto.PageResponse;
import com.itops.manager.dto.TicketDtos.CommentRequest;
import com.itops.manager.dto.TicketDtos.TicketAssignRequest;
import com.itops.manager.dto.TicketDtos.TicketCreateRequest;
import com.itops.manager.dto.TicketDtos.TicketDetail;
import com.itops.manager.dto.TicketDtos.TicketItem;
import com.itops.manager.dto.TicketDtos.TicketStatusRequest;
import com.itops.manager.dto.TicketDtos.TicketTriageRequest;
import com.itops.manager.dto.TicketDtos.WorkloadItem;
import com.itops.manager.entity.AuditAction;
import com.itops.manager.entity.SupportTicket;
import com.itops.manager.entity.TicketComment;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.SupportTicketRepository;
import com.itops.manager.repository.TicketCommentRepository;
import com.itops.manager.repository.query.TicketQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Destek talepleri.
 *
 * Veritabaninin zorladıkları (Java'da tekrar yok): geçerli durum geçişleri ve yeniden açmama
 * (fn_tickets_guard), atananın aktif IT_STAFF olması (fn_assert_it_staff; ADMIN atanamaz),
 * RESOLVED/CLOSED için çözüm notu (ck_tickets_resolution_note), IN_PROGRESS/WAITING için atanan
 * (ck_tickets_assignee_required), resolved_at, durum geçmişi ve bildirimler (trigger).
 *
 * Service'in sorumluluğu: satır bazlı görünürlük (EMPLOYEE yalnızca kendi talebi), EMPLOYEE öncelik
 * belirleyemez, EMPLOYEE yalnızca kendine zimmetli cihazı bağlar, updated_by_id = oturumdaki çalışan,
 * "kapatırken açıklama zorunlu" (RESOLVED'dan CLOSED'a geçişte de yeni kapanış notu istenir),
 * kapalı talebe yorum eklenmez, audit log.
 */
@Service
public class TicketService {

    static final String ENTITY_TYPE = "support_tickets";
    private static final int NOTE_MAX = 1000;

    private final SupportTicketRepository tickets;
    private final TicketCommentRepository comments;
    private final TicketQueryRepository queries;
    private final AssetRepository assetRepository;
    private final ActorResolver actors;
    private final AuditLogService audit;

    public TicketService(SupportTicketRepository tickets, TicketCommentRepository comments, TicketQueryRepository queries,
                         AssetRepository assetRepository, ActorResolver actors, AuditLogService audit) {
        this.tickets = tickets;
        this.comments = comments;
        this.queries = queries;
        this.assetRepository = assetRepository;
        this.actors = actors;
        this.audit = audit;
    }

    /** EMPLOYEE için requester filtresi zorla kendisi yapılır (başkasının talebini listeleyemez). */
    @Transactional(readOnly = true)
    public PageResponse<TicketItem> list(AuthenticatedUser caller, TicketQueryRepository.Filter f, Pageable pageable) {
        if (caller.isEmployee()) {
            f = new TicketQueryRepository.Filter(f.status(), f.open(), f.priority(), f.category(), null, null,
                    actors.employeeId(caller), f.assetId(), f.q());
        }
        return queries.search(f, pageable);
    }

    @Transactional(readOnly = true)
    public TicketDetail get(AuthenticatedUser caller, Integer ticketId) {
        SupportTicket t = loadVisible(caller, ticketId);
        return detail(t);
    }

    @Transactional(readOnly = true)
    public List<WorkloadItem> workload() {
        return queries.workload();
    }

    @Transactional
    public TicketDetail create(AuthenticatedUser caller, TicketCreateRequest r) {
        Integer me = actors.employeeId(caller);
        if (caller.isEmployee() && r.priority() != null) {
            throw ApiException.forbidden("Öncelik yalnızca BT personeli tarafından belirlenir");
        }
        if (r.assetId() != null) {
            if (!assetRepository.existsById(r.assetId())) {
                throw ApiException.badRequest("Cihaz bulunamadı: " + r.assetId());
            }
            if (caller.isEmployee() && !assetRepository.isActivelyAssignedTo(r.assetId(), me)) {
                throw ApiException.forbidden("Talebe yalnızca size zimmetli bir cihazı bağlayabilirsiniz");
            }
        }
        SupportTicket t = new SupportTicket();
        t.setRequesterId(me);
        t.setTitle(r.title().trim());
        t.setDescription(UserService.blankToNull(r.description()));
        t.setTicketType(r.ticketType() == null ? "INCIDENT" : r.ticketType());
        t.setCategory(r.category() == null ? "OTHER" : r.category());
        t.setPriority(r.priority() == null ? "MEDIUM" : r.priority());
        t.setAssetId(r.assetId());
        t.setUpdatedById(me);
        tickets.saveAndFlush(t);
        audit.record(caller.userId(), AuditAction.CREATE, ENTITY_TYPE, t.getTicketId(), null, snapshot(t));
        return detail(t);
    }

    /** Sınıflandırma: öncelik / kategori / tür (ADMIN, IT_STAFF). */
    @Transactional
    public TicketDetail triage(AuthenticatedUser caller, Integer ticketId, TicketTriageRequest r) {
        SupportTicket t = load(ticketId);
        Map<String, Object> before = snapshot(t);
        if (r.priority() != null) t.setPriority(r.priority());
        if (r.category() != null) t.setCategory(r.category());
        if (r.ticketType() != null) t.setTicketType(r.ticketType());
        Map<String, Object> after = snapshot(t);
        if (!after.equals(before)) {
            t.setUpdatedById(actors.employeeId(caller));
            tickets.flush();
            audit.record(caller.userId(), AuditAction.UPDATE, ENTITY_TYPE, ticketId, before, after);
        }
        return detail(t);
    }

    /** Atama / yeniden atama. Atanan aktif IT_STAFF olmalı (DB: fn_assert_it_staff). */
    @Transactional
    public TicketDetail assign(AuthenticatedUser caller, Integer ticketId, TicketAssignRequest r) {
        SupportTicket t = load(ticketId);
        if (Objects.equals(t.getAssignedToId(), r.assigneeId())) {
            return detail(t);
        }
        Integer before = t.getAssignedToId();
        t.setAssignedToId(r.assigneeId());
        t.setUpdatedById(actors.employeeId(caller));
        tickets.flush();
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("assignedToId", before);
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("assignedToId", r.assigneeId());
        audit.record(caller.userId(), AuditAction.UPDATE, ENTITY_TYPE, ticketId, o, n);
        return detail(t);
    }

    /**
     * Durum değişikliği. Geçerli geçişler DB'de (OPEN->IN_PROGRESS|CLOSED, IN_PROGRESS->WAITING|RESOLVED|CLOSED,
     * WAITING->IN_PROGRESS|CLOSED, RESOLVED->CLOSED; CLOSED sonlu). RESOLVED/CLOSED için açıklama zorunlu.
     * IT_STAFF atanmamış talebi işleme alırsa kendisine atanır (kolaylık).
     */
    @Transactional
    public TicketDetail changeStatus(AuthenticatedUser caller, Integer ticketId, TicketStatusRequest r) {
        SupportTicket t = load(ticketId);
        String from = t.getStatus();
        String to = r.status();
        if (from.equals(to)) {
            return detail(t);
        }
        String note = UserService.blankToNull(r.note());
        if (("RESOLVED".equals(to) || "CLOSED".equals(to)) && note == null) {
            throw ApiException.badRequest(("CLOSED".equals(to) ? "Kapanış" : "Çözüm") + " açıklaması zorunludur");
        }
        Integer me = actors.employeeId(caller);
        if ("RESOLVED".equals(to)) {
            t.setResolutionNote(note);
        } else if ("CLOSED".equals(to)) {
            String prev = t.getResolutionNote();
            String combined = prev == null ? note : prev + "\n— Kapanış notu: " + note;
            t.setResolutionNote(combined.length() > NOTE_MAX ? combined.substring(0, NOTE_MAX) : combined);
        }
        if ("IN_PROGRESS".equals(to) && t.getAssignedToId() == null && caller.role() == UserRole.IT_STAFF) {
            t.setAssignedToId(me);
        }
        t.setStatus(to);
        t.setUpdatedById(me);
        tickets.flush();   // fn_tickets_guard / ck_* burada çalışır

        Map<String, Object> n = new LinkedHashMap<>();
        n.put("status", to);
        n.put("note", note);
        audit.record(caller.userId(), AuditAction.STATUS_CHANGE, ENTITY_TYPE, ticketId, Map.of("status", from), n);
        return detail(t);
    }

    @Transactional
    public TicketDetail comment(AuthenticatedUser caller, Integer ticketId, CommentRequest r) {
        SupportTicket t = loadVisible(caller, ticketId);
        if ("CLOSED".equals(t.getStatus())) {
            throw ApiException.conflict("Kapatılmış talebe yorum eklenemez");
        }
        comments.saveAndFlush(new TicketComment(ticketId, actors.employeeId(caller), r.body().trim()));
        return detail(t);
    }

    // ------------------------------------------------------------------ yardımcılar

    private SupportTicket load(Integer ticketId) {
        return tickets.findById(ticketId).orElseThrow(() -> ApiException.notFound("Talep bulunamadı: " + ticketId));
    }

    private SupportTicket loadVisible(AuthenticatedUser caller, Integer ticketId) {
        SupportTicket t = load(ticketId);
        if (caller.isEmployee() && !t.getRequesterId().equals(actors.employeeId(caller))) {
            throw ApiException.forbidden("Yalnızca kendi taleplerinizi görebilirsiniz");
        }
        return t;
    }

    private TicketDetail detail(SupportTicket t) {
        Integer id = t.getTicketId();
        TicketItem item = queries.find(id).orElseThrow(() -> ApiException.notFound("Talep bulunamadı: " + id));
        return new TicketDetail(item, t.getDescription(), t.getResolutionNote(), queries.resolutionMinutes(id),
                queries.comments(id), queries.history(id));
    }

    private static Map<String, Object> snapshot(SupportTicket t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", t.getTitle());
        m.put("ticketType", t.getTicketType());
        m.put("category", t.getCategory());
        m.put("priority", t.getPriority());
        m.put("status", t.getStatus());
        m.put("assetId", t.getAssetId());
        m.put("assignedToId", t.getAssignedToId());
        return m;
    }
}
