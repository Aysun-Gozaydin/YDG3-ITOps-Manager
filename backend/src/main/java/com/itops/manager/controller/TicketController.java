package com.itops.manager.controller;

import com.itops.manager.dto.PageResponse;
import com.itops.manager.dto.TicketDtos.CommentRequest;
import com.itops.manager.dto.TicketDtos.TicketAssignRequest;
import com.itops.manager.dto.TicketDtos.TicketCreateRequest;
import com.itops.manager.dto.TicketDtos.TicketDetail;
import com.itops.manager.dto.TicketDtos.TicketItem;
import com.itops.manager.dto.TicketDtos.TicketStatusRequest;
import com.itops.manager.dto.TicketDtos.TicketTriageRequest;
import com.itops.manager.dto.TicketDtos.WorkloadItem;
import com.itops.manager.repository.query.TicketQueryRepository;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Destek talepleri.
 *  GET liste / GET {id} / POST / POST {id}/comments: tüm roller (EMPLOYEE yalnızca kendi talepleri, Service).
 *  PATCH {id} (sınıflandırma), {id}/assign, {id}/status, GET workload: ADMIN + IT_STAFF (SecurityConfig).
 *  Silme yok; talep yeniden açılmaz.
 */
@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    /** mine=true: bana atanmış talepler (IT_STAFF is listesi). */
    @GetMapping
    public PageResponse<TicketItem> list(@AuthenticationPrincipal AuthenticatedUser caller,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) Boolean open,
                                         @RequestParam(required = false) String priority,
                                         @RequestParam(required = false) String category,
                                         @RequestParam(required = false) Integer assigneeId,
                                         @RequestParam(required = false) Boolean unassigned,
                                         @RequestParam(required = false) Boolean mine,
                                         @RequestParam(required = false) Integer requesterId,
                                         @RequestParam(required = false) Integer assetId,
                                         @RequestParam(required = false) String q,
                                         Pageable pageable) {
        Integer assignee = Boolean.TRUE.equals(mine) ? caller.employeeId() : assigneeId;
        return service.list(caller, new TicketQueryRepository.Filter(status, open, priority, category, assignee,
                unassigned, requesterId, assetId, q), pageable);
    }

    @GetMapping("/workload")
    public List<WorkloadItem> workload() {
        return service.workload();
    }

    @GetMapping("/{id:\\d+}")
    public TicketDetail get(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id) {
        return service.get(caller, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetail create(@AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody TicketCreateRequest r) {
        return service.create(caller, r);
    }

    @PatchMapping("/{id:\\d+}")
    public TicketDetail triage(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                               @Valid @RequestBody TicketTriageRequest r) {
        return service.triage(caller, id, r);
    }

    @PatchMapping("/{id:\\d+}/assign")
    public TicketDetail assign(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                               @RequestBody TicketAssignRequest r) {
        return service.assign(caller, id, r);
    }

    @PatchMapping("/{id:\\d+}/status")
    public TicketDetail status(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                               @Valid @RequestBody TicketStatusRequest r) {
        return service.changeStatus(caller, id, r);
    }

    @PostMapping("/{id:\\d+}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetail comment(@AuthenticationPrincipal AuthenticatedUser caller, @PathVariable Integer id,
                                @Valid @RequestBody CommentRequest r) {
        return service.comment(caller, id, r);
    }
}
