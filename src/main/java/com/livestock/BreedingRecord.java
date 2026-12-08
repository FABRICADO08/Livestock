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

@Entity
@Table(name = "breeding_records")
public class BreedingRecord {
    public static final String HEAT = "HEAT";
    public static final String MATING = "MATING";
    public static final String PREGNANCY_CONFIRMATION = "PREGNANCY_CONFIRMATION";
    public static final String PREGNANCY_OUTCOME = "PREGNANCY_OUTCOME";
    public static final String BIRTH = "BIRTH";

    @Id
    @Column(name = "id", length = 64)
    private String id;
    @JsonProperty("livestock_id")
    @Column(name = "livestock_id", nullable = false, length = 64)
    private String livestockId;
    @JsonProperty("event_type")
    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;
    @JsonProperty("event_date")
    @Column(name = "event_date", nullable = false, length = 32)
    private String eventDate;
    @JsonProperty("expected_birth_date")
    @Column(name = "expected_birth_date", length = 32)
    private String expectedBirthDate;
    @JsonProperty("sire_id")
    @Column(name = "sire_id", length = 64)
    private String sireId;
    @Column(name = "outcome", length = 40)
    private String outcome;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;
    @JsonProperty("offspring_ids")
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "offspring_ids", columnDefinition = "jsonb", nullable = false)
    private List<String> offspringIds = new ArrayList<>();
    @JsonProperty("created_by_email")
    @Column(name = "created_by_email", length = 320)
    private String createdByEmail;
    @JsonProperty("created_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at")
    private Date createdAt;
    @JsonProperty("updated_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at")
    private Date updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getEventDate() { return eventDate; }
    public void setEventDate(String eventDate) { this.eventDate = eventDate; }
    public String getExpectedBirthDate() { return expectedBirthDate; }
    public void setExpectedBirthDate(String expectedBirthDate) { this.expectedBirthDate = expectedBirthDate; }
    public String getSireId() { return sireId; }
    public void setSireId(String sireId) { this.sireId = sireId; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public List<String> getOffspringIds() { return offspringIds; }
    public void setOffspringIds(List<String> offspringIds) { this.offspringIds = offspringIds == null ? new ArrayList<>() : offspringIds; }
    public String getCreatedByEmail() { return createdByEmail; }
    public void setCreatedByEmail(String createdByEmail) { this.createdByEmail = createdByEmail; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
