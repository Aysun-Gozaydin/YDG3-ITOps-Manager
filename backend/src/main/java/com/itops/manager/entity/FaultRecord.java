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
 * fault_records (tablo 17): talepten ayrı arıza kaydı; ticket_id doluysa aynı cihaza ait talep olmalı
 * (bileşik FK). RESOLVED/UNRESOLVED <=> resolved_at ve çözüm notu dolu (CHECK). Silinmez.
 */
@Entity
@Table(name = "fault_records")
@DynamicUpdate
public class FaultRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "fault_id")
    private Integer faultId;

    @Column(name = "asset_id", nullable = false, updatable = false)
    private Integer assetId;

    @Column(name = "ticket_id")
    private Integer ticketId;

    @Column(name = "reported_by_id", nullable = false, updatable = false)
    private Integer reportedById;

    @Column(name = "fault_type", nullable = false, length = 20)
    private String faultType = "HARDWARE";

    @Column(name = "severity", nullable = false, length = 20)
    private String severity = "MEDIUM";

    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "cause", length = 500)
    private String cause;

    @Column(name = "action_taken", length = 500)
    private String actionTaken;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "OPEN";

    @Generated
    @Column(name = "reported_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime reportedAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    public Integer getFaultId() { return faultId; }
    public Integer getAssetId() { return assetId; }
    public void setAssetId(Integer assetId) { this.assetId = assetId; }
    public Integer getTicketId() { return ticketId; }
    public void setTicketId(Integer ticketId) { this.ticketId = ticketId; }
    public Integer getReportedById() { return reportedById; }
    public void setReportedById(Integer reportedById) { this.reportedById = reportedById; }
    public String getFaultType() { return faultType; }
    public void setFaultType(String faultType) { this.faultType = faultType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCause() { return cause; }
    public void setCause(String cause) { this.cause = cause; }
    public String getActionTaken() { return actionTaken; }
    public void setActionTaken(String actionTaken) { this.actionTaken = actionTaken; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public OffsetDateTime getReportedAt() { return reportedAt; }
    public OffsetDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(OffsetDateTime resolvedAt) { this.resolvedAt = resolvedAt; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
