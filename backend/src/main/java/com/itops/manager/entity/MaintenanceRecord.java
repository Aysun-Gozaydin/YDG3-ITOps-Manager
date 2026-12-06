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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * maintenance_records (tablo 18). Geçerli geçişler, atananın IT_STAFF olması, emekli cihazda başlatmama,
 * started/completed tarihlerinin otomatik doldurulmasi (fn_maintenance_guard), cihaz durum senkronu
 * (fn_maintenance_sync_asset) ve durum geçmişi (fn_maintenance_history, updated_by_id'den) trigger'dadir.
 * started_date / completed_date'i trigger yazar; entity bu sütunları yazmaz (cevap JDBC sorgusundan okunur).
 */
@Entity
@Table(name = "maintenance_records")
@DynamicUpdate
public class MaintenanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "maintenance_id")
    private Integer maintenanceId;

    @Column(name = "asset_id", nullable = false, updatable = false)
    private Integer assetId;

    @Column(name = "ticket_id")
    private Integer ticketId;

    @Column(name = "fault_id")
    private Integer faultId;

    @Column(name = "maintenance_type", nullable = false, length = 20)
    private String maintenanceType;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PLANNED";

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    // Trigger (fn_maintenance_guard) doldurur; Hibernate yazmaz. Güncel değer sorgu katmanından okunur.
    @Column(name = "started_date", insertable = false, updatable = false)
    private LocalDate startedDate;

    @Column(name = "completed_date", insertable = false, updatable = false)
    private LocalDate completedDate;

    @Column(name = "assigned_to_id")
    private Integer assignedToId;

    @Column(name = "cost", precision = 12, scale = 2)
    private BigDecimal cost;

    @Column(name = "covered_by_warranty", nullable = false)
    private boolean coveredByWarranty;

    @Column(name = "service_provider", length = 150)
    private String serviceProvider;

    @Column(name = "description")
    private String description;

    @Column(name = "parts_replaced", length = 500)
    private String partsReplaced;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "updated_by_id", nullable = false)
    private Integer updatedById;

    public Integer getMaintenanceId() { return maintenanceId; }
    public Integer getAssetId() { return assetId; }
    public void setAssetId(Integer assetId) { this.assetId = assetId; }
    public Integer getTicketId() { return ticketId; }
    public void setTicketId(Integer ticketId) { this.ticketId = ticketId; }
    public Integer getFaultId() { return faultId; }
    public void setFaultId(Integer faultId) { this.faultId = faultId; }
    public String getMaintenanceType() { return maintenanceType; }
    public void setMaintenanceType(String maintenanceType) { this.maintenanceType = maintenanceType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(LocalDate scheduledDate) { this.scheduledDate = scheduledDate; }
    public LocalDate getStartedDate() { return startedDate; }
    public LocalDate getCompletedDate() { return completedDate; }
    public Integer getAssignedToId() { return assignedToId; }
    public void setAssignedToId(Integer assignedToId) { this.assignedToId = assignedToId; }
    public BigDecimal getCost() { return cost; }
    public void setCost(BigDecimal cost) { this.cost = cost; }
    public boolean isCoveredByWarranty() { return coveredByWarranty; }
    public void setCoveredByWarranty(boolean coveredByWarranty) { this.coveredByWarranty = coveredByWarranty; }
    public String getServiceProvider() { return serviceProvider; }
    public void setServiceProvider(String serviceProvider) { this.serviceProvider = serviceProvider; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPartsReplaced() { return partsReplaced; }
    public void setPartsReplaced(String partsReplaced) { this.partsReplaced = partsReplaced; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Integer getUpdatedById() { return updatedById; }
    public void setUpdatedById(Integer updatedById) { this.updatedById = updatedById; }
}
