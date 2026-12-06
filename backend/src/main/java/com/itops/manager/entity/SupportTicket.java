package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

/**
 * support_tickets (01_schema.sql, tablo 14). Mevcut durum burada; durum geçmişi trigger ile
 * ticket_status_history'ye yazılır (updated_by_id'den). Geçerli geçişler, atananın IT_STAFF olması,
 * resolved_at ve bildirimler trigger'dadir (fn_tickets_guard / _history / _notify).
 * @DynamicUpdate: yalnızca değişen sütunlar yazılır (trigger'in yazdığı resolved_at ezilmez).
 * Talep silinmez (trg_tickets_no_delete), yeniden açılmaz (CLOSED sonlu).
 */
@Entity
@Table(name = "support_tickets")
@DynamicUpdate
public class SupportTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ticket_id")
    private Integer ticketId;

    @Column(name = "requester_id", nullable = false, updatable = false)
    private Integer requesterId;

    @Column(name = "asset_id")
    private Integer assetId;

    @Column(name = "assigned_to_id")
    private Integer assignedToId;

    @Column(name = "ticket_type", nullable = false, length = 20)
    private String ticketType;

    @Column(name = "category", nullable = false, length = 20)
    private String category;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description")
    private String description;

    @Column(name = "priority", nullable = false, length = 20)
    private String priority = "MEDIUM";

    @Column(name = "status", nullable = false, length = 20)
    private String status = "OPEN";

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    // Trigger (fn_tickets_guard) doldurur; Hibernate hiç yazmaz.
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "resolved_at", insertable = false, updatable = false)
    private OffsetDateTime resolvedAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "updated_by_id", nullable = false)
    private Integer updatedById;

    public Integer getTicketId() { return ticketId; }
    public Integer getRequesterId() { return requesterId; }
    public void setRequesterId(Integer requesterId) { this.requesterId = requesterId; }
    public Integer getAssetId() { return assetId; }
    public void setAssetId(Integer assetId) { this.assetId = assetId; }
    public Integer getAssignedToId() { return assignedToId; }
    public void setAssignedToId(Integer assignedToId) { this.assignedToId = assignedToId; }
    public String getTicketType() { return ticketType; }
    public void setTicketType(String ticketType) { this.ticketType = ticketType; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getResolvedAt() { return resolvedAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Integer getUpdatedById() { return updatedById; }
    public void setUpdatedById(Integer updatedById) { this.updatedById = updatedById; }
}
