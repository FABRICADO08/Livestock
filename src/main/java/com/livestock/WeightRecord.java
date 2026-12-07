package com.livestock;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * A dated animal weight measurement. Edits and removals are retained in the
 * change history; normal list responses exclude soft-deleted measurements.
 */
@Document(collection = "weight_records")
@CompoundIndex(name = "weight_livestock_measured_idx", def = "{'livestock_id': 1, 'measured_at': 1}")
public class WeightRecord {

    @Id
    private String id;

    @JsonProperty("livestock_id")
    @Field("livestock_id")
    private String livestockId;

    private Double weight;

    private String unit = "kg";

    @JsonProperty("weight_kg")
    @Field("weight_kg")
    private Double weightKg;

    @JsonProperty("measured_at")
    @Field("measured_at")
    private String measuredAt;

    private String notes;

    private String source;

    @JsonProperty("created_by_email")
    @Field("created_by_email")
    private String createdByEmail;

    @JsonProperty("created_at")
    @Field("created_at")
    private Date createdAt = new Date();

    @JsonProperty("updated_by_email")
    @Field("updated_by_email")
    private String updatedByEmail;

    @JsonProperty("updated_at")
    @Field("updated_at")
    private Date updatedAt;

    private Boolean deleted = false;

    @JsonProperty("deleted_by_email")
    @Field("deleted_by_email")
    private String deletedByEmail;

    @JsonProperty("deleted_at")
    @Field("deleted_at")
    private Date deletedAt;

    @JsonProperty("change_history")
    @Field("change_history")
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
}
