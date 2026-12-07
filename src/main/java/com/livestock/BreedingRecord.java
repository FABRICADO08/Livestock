package com.livestock;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "breeding_records")
public class BreedingRecord {
    public static final String HEAT = "HEAT";
    public static final String MATING = "MATING";
    public static final String PREGNANCY_CONFIRMATION = "PREGNANCY_CONFIRMATION";
    public static final String PREGNANCY_OUTCOME = "PREGNANCY_OUTCOME";
    public static final String BIRTH = "BIRTH";

    @Id
    private String id;
    @JsonProperty("livestock_id")
    @Field("livestock_id")
    private String livestockId;
    @JsonProperty("event_type")
    @Field("event_type")
    private String eventType;
    @JsonProperty("event_date")
    @Field("event_date")
    private String eventDate;
    @JsonProperty("expected_birth_date")
    @Field("expected_birth_date")
    private String expectedBirthDate;
    @JsonProperty("sire_id")
    @Field("sire_id")
    private String sireId;
    private String outcome;
    private String notes;
    @JsonProperty("offspring_ids")
    @Field("offspring_ids")
    private List<String> offspringIds = new ArrayList<>();
    @JsonProperty("created_by_email")
    @Field("created_by_email")
    private String createdByEmail;
    @JsonProperty("created_at")
    @Field("created_at")
    private Date createdAt;
    @JsonProperty("updated_at")
    @Field("updated_at")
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
}
