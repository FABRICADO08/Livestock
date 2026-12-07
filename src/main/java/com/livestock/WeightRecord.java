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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * A dated animal weight measurement. Edits and removals are retained in the
 * change history; normal list responses exclude soft-deleted measurements.
 */
@Entity
@Table(name = "weight_records")
public class WeightRecord {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @JsonProperty("livestock_id")
    @Column(name = "livestock_id", nullable = false, length = 64)
    private String livestockId;

    private Double weight;

    @Column(name = "unit", length = 12)
    private String unit = "kg";

    @JsonProperty("weight_kg")
    @Column(name = "weight_kg")
    private Double weightKg;

    @JsonProperty("measured_at")
    @Column(name = "measured_at", length = 32)
    private String measuredAt;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @Column(name = "source", length = 120)
    private String source;

    @JsonProperty("created_by_email")
    @Column(name = "created_by_email", length = 320)
    private String createdByEmail;

    @JsonProperty("created_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at")
    private Date createdAt = new Date();

    @JsonProperty("updated_by_email")
    @Column(name = "updated_by_email", length = 320)
    private String updatedByEmail;

    @JsonProperty("updated_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at")
    private Date updatedAt;

    @Column(name = "deleted", nullable = false)
    private Boolean deleted = false;

    @JsonProperty("deleted_by_email")
    @Column(name = "deleted_by_email", length = 320)
    private String deletedByEmail;

    @JsonProperty("deleted_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "deleted_at")
    private Date deletedAt;

    @JsonProperty("change_history")
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "change_history", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, Object>> changeHistory = new ArrayList<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public Double getWeight() { return weight; }
    public void setWeight(Double weight) { this.weight = weight; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public Double getWeightKg() { return weightKg; }
    public void setWeightKg(Double weightKg) { this.weightKg = weightKg; }
    public String getMeasuredAt() { return measuredAt; }
    public void setMeasuredAt(String measuredAt) { this.measuredAt = measuredAt; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getCreatedByEmail() { return createdByEmail; }
    public void setCreatedByEmail(String createdByEmail) { this.createdByEmail = createdByEmail; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public String getUpdatedByEmail() { return updatedByEmail; }
    public void setUpdatedByEmail(String updatedByEmail) { this.updatedByEmail = updatedByEmail; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    public Boolean getDeleted() { return deleted; }
    public void setDeleted(Boolean deleted) { this.deleted = deleted; }
    public String getDeletedByEmail() { return deletedByEmail; }
    public void setDeletedByEmail(String deletedByEmail) { this.deletedByEmail = deletedByEmail; }
    public Date getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Date deletedAt) { this.deletedAt = deletedAt; }
    public List<Map<String, Object>> getChangeHistory() { return changeHistory; }
    public void setChangeHistory(List<Map<String, Object>> changeHistory) {
        this.changeHistory = changeHistory == null ? new ArrayList<>() : changeHistory;
    }
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
