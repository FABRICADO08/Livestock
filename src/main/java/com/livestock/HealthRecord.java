package com.livestock;

import jakarta.persistence.Column;
import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Date;

/**
 * A health event for one animal: a vaccination, treatment or checkup.
 * Records with a next_due_date drive the due/overdue vaccination reminders
 * on the dashboard and in notifications.
 */
@Entity
@Table(name = "health_records")
public class HealthRecord {

    public static final String TYPE_VACCINATION = "Vaccination";
    public static final String TYPE_TREATMENT = "Treatment";
    public static final String TYPE_CHECKUP = "Checkup";
    public static final String TYPE_DEWORMING = "Deworming";
    public static final String TYPE_DIAGNOSIS = "Diagnosis";
    public static final String TYPE_VET_VISIT = "Vet Visit";

    @Id
    @Column(name = "id", length = 64)
    private String id;

        @JsonProperty("livestock_id")
    @Column(name = "livestock_id", nullable = false, length = 64)
    private String livestockId;

    // Vaccination, Treatment or Checkup
    @Column(name = "type", length = 80)
    private String type;

    // Date the event happened, YYYY-MM-DD
    @JsonProperty("record_date")
    @Column(name = "record_date", length = 32)
    private String recordDate;

    @JsonAlias("vet")
    @Column(name = "vet", length = 255)
    private String vet;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    // Optional follow-up date (YYYY-MM-DD) used for vaccination reminders
    @JsonProperty("next_due_date")
    @Column(name = "next_due_date", length = 32)
    private String nextDueDate;

    @JsonAlias("created_by_email")
    @Column(name = "created_by_email", length = 320)
    private String createdByEmail;

    @Convert(converter = UtcDateTimeConverter.class)

    @Column(name = "created_at")
    private Date createdAt = new Date();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getLivestockId() {
        return livestockId;
    }

    public void setLivestockId(String livestockId) {
        this.livestockId = livestockId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getRecordDate() {
        return recordDate;
    }

    public void setRecordDate(String recordDate) {
        this.recordDate = recordDate;
    }

    public String getVet() {
        return vet;
    }

    public void setVet(String vet) {
        this.vet = vet;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getNextDueDate() {
        return nextDueDate;
    }

    public void setNextDueDate(String nextDueDate) {
        this.nextDueDate = nextDueDate;
    }

    public String getCreatedByEmail() {
        return createdByEmail;
    }

    public void setCreatedByEmail(String createdByEmail) {
        this.createdByEmail = createdByEmail;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
