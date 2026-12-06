package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * warranty_service_records (tablo 20): garanti kapsamında servise gönderim. Garanti kapsamı iddiası
 * gönderim tarihinde garanti süresi içinde olmalı (fn_warranty_service_guard). SENT <=> returned_date boş (CHECK).
 */
@Entity
@Table(name = "warranty_service_records")
@DynamicUpdate
public class WarrantyServiceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "warranty_service_id")
    private Integer warrantyServiceId;

    @Column(name = "asset_id", nullable = false, updatable = false)
    private Integer assetId;

    @Column(name = "ticket_id")
    private Integer ticketId;

    @Column(name = "supplier_id")
    private Integer supplierId;

    @Column(name = "sent_date", nullable = false)
    private LocalDate sentDate;

    @Column(name = "returned_date")
    private LocalDate returnedDate;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "SENT";

    @Column(name = "covered_by_warranty", nullable = false)
    private boolean coveredByWarranty = true;

    @Column(name = "cost", precision = 12, scale = 2)
    private BigDecimal cost;

    @Column(name = "issue_description", nullable = false)
    private String issueDescription;

    @Column(name = "result_note", length = 1000)
    private String resultNote;

    @Column(name = "created_by_id", nullable = false, updatable = false)
    private Integer createdById;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Integer getWarrantyServiceId() { return warrantyServiceId; }
    public Integer getAssetId() { return assetId; }
    public void setAssetId(Integer assetId) { this.assetId = assetId; }
    public Integer getTicketId() { return ticketId; }
    public void setTicketId(Integer ticketId) { this.ticketId = ticketId; }
    public Integer getSupplierId() { return supplierId; }
    public void setSupplierId(Integer supplierId) { this.supplierId = supplierId; }
    public LocalDate getSentDate() { return sentDate; }
    public void setSentDate(LocalDate sentDate) { this.sentDate = sentDate; }
    public LocalDate getReturnedDate() { return returnedDate; }
    public void setReturnedDate(LocalDate returnedDate) { this.returnedDate = returnedDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isCoveredByWarranty() { return coveredByWarranty; }
    public void setCoveredByWarranty(boolean coveredByWarranty) { this.coveredByWarranty = coveredByWarranty; }
    public BigDecimal getCost() { return cost; }
    public void setCost(BigDecimal cost) { this.cost = cost; }
    public String getIssueDescription() { return issueDescription; }
    public void setIssueDescription(String issueDescription) { this.issueDescription = issueDescription; }
    public String getResultNote() { return resultNote; }
    public void setResultNote(String resultNote) { this.resultNote = resultNote; }
    public Integer getCreatedById() { return createdById; }
    public void setCreatedById(Integer createdById) { this.createdById = createdById; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
