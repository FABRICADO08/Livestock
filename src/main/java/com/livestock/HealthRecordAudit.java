package com.livestock;

import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.Date;
import java.util.UUID;

/** Immutable before/after snapshot of a health-record change. */
@Entity
@Table(name = "health_record_audit")
public class HealthRecordAudit {
    @Id
    @Column(name = "id", length = 64)
    private String id;
    @Column(name = "record_id", nullable = false, length = 64)
    private String recordId;
    @Column(name = "livestock_id", nullable = false, length = 64)
    private String livestockId;
    @Column(name = "action", nullable = false, length = 24)
    private String action;
    @Column(name = "changed_by_email", nullable = false, length = 320)
    private String changedByEmail;
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "changed_at", nullable = false)
    private Date changedAt;
    @Column(name = "record_type", length = 80)
    private String type;
    @Column(name = "record_date", length = 32)
    private String recordDate;
    @Column(name = "provider", length = 255)
    private String provider;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;
    @Column(name = "next_due_date", length = 32)
    private String nextDueDate;

    @PrePersist
    void assignId() { if (id == null || id.isBlank()) id = UUID.randomUUID().toString(); }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRecordId() { return recordId; }
    public void setRecordId(String recordId) { this.recordId = recordId; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getChangedByEmail() { return changedByEmail; }
    public void setChangedByEmail(String changedByEmail) { this.changedByEmail = changedByEmail; }
    public Date getChangedAt() { return changedAt; }
    public void setChangedAt(Date changedAt) { this.changedAt = changedAt; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getRecordDate() { return recordDate; }
    public void setRecordDate(String recordDate) { this.recordDate = recordDate; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getNextDueDate() { return nextDueDate; }
    public void setNextDueDate(String nextDueDate) { this.nextDueDate = nextDueDate; }
}
