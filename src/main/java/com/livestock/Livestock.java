package com.livestock;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "livestock")
public class Livestock {

    @Id
    private String id;

    private String species;
    private String breed;

    @JsonProperty("rfid_tag")
    @Field("rfid_tag")
    private String rfidTag;

    @Field("rfid_tag_normalized")
    private String rfidTagNormalized;

    private String colour;
    private String markings;

    @JsonProperty("dam_id")
    @Field("dam_id")
    private String damId;

    @JsonProperty("sire_id")
    @Field("sire_id")
    private String sireId;

    @JsonProperty("ownership_history")
    @Field("ownership_history")
    private List<Map<String, Object>> ownershipHistory = new ArrayList<>();
    private Integer age;
    private Double weight;

    @JsonProperty("health_status")
    @Field("health_status")
    private String healthStatus;

    private String gender;
    private String classification;

    @JsonProperty("date_of_birth")
    @Field("date_of_birth")
    private String dateOfBirth;

    @JsonProperty("acquisition_date")
    @Field("acquisition_date")
    private String acquisitionDate;

    @JsonProperty("production_type")
    @Field("production_type")
    private String productionType;

    @JsonProperty("vaccination_status")
    @Field("vaccination_status")
    private String vaccinationStatus;

    private String location;

    @JsonProperty("id_tag")
    @Field("id_tag")
    private String idTag;

    @Field("id_tag_normalized")
    private String idTagNormalized;

    private String notes;

    @JsonProperty("registration_date")
    @Field("registration_date")
    private Date registrationDate;

    @JsonAlias("created_by")
    @Field("created_by")
    private String createdBy;

    @JsonAlias("updated_by")
    @Field("updated_by")
    private String updatedBy;

    @JsonAlias("created_by_email")
    @Field("created_by_email")
    private String createdByEmail;

    @JsonAlias("updated_by_email")
    @Field("updated_by_email")
    private String updatedByEmail;

    @JsonAlias("created_at")
    @Field("created_at")
    private Date createdAt;

    @JsonAlias("updated_at")
    @Field("updated_at")
    private Date updatedAt;

    @JsonProperty("for_sale")
    @Field("for_sale")
    private Boolean forSale = Boolean.TRUE;

    @JsonProperty("price")
    @Field("price")
    private Double price;

    // Lifecycle status: ACTIVE (default), SOLD or DEAD. SOLD/DEAD are excluded
    // from the main animal lists.
    @JsonAlias("status")
    @Field("status")
    private String status = "ACTIVE";

    @Field("archived")
    private boolean archived = false;

    @Field("archived_at")
    private Date archivedAt;

    @Field("restored_at")
    private Date restoredAt;

    // Photos uploaded for this animal; each entry is a URL served by
    // PhotoController (/api/livestock/photos/{id}).
    @JsonProperty("photo_urls")
    @Field("photo_urls")
    private List<String> photoUrls = new ArrayList<>();

    // Transient input used by admins to assign a record to a seller (USER) on
    // create/update. Never persisted - ownership is stored via created_by_email.
    @JsonProperty("owner_email")
    @org.springframework.data.annotation.Transient
    private String ownerEmail;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSpecies() {
        return species;
    }

    public void setSpecies(String species) {
        this.species = species;
    }

    public String getBreed() {
        return breed;
    }

    public void setBreed(String breed) {
        this.breed = breed;
    }

    public String getRfidTag() { return rfidTag; }
    public void setRfidTag(String rfidTag) {
        this.rfidTag = rfidTag;
        this.rfidTagNormalized = normalizeRfidTag(rfidTag);
    }
    String getRfidTagNormalized() { return rfidTagNormalized; }
    void setRfidTagNormalized(String value) { this.rfidTagNormalized = value; }
    public static String normalizeRfidTag(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(java.util.Locale.ROOT);
    }
    public String getColour() { return colour; }
    public void setColour(String colour) { this.colour = colour; }
    public String getMarkings() { return markings; }
    public void setMarkings(String markings) { this.markings = markings; }
    public String getDamId() { return damId; }
    public void setDamId(String damId) { this.damId = damId; }
    public String getSireId() { return sireId; }
    public void setSireId(String sireId) { this.sireId = sireId; }
    public List<Map<String, Object>> getOwnershipHistory() { return ownershipHistory; }
    public void setOwnershipHistory(List<Map<String, Object>> ownershipHistory) {
        this.ownershipHistory = ownershipHistory == null ? new ArrayList<>() : ownershipHistory;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    public String getHealthStatus() {
        return healthStatus;
    }

    public void setHealthStatus(String healthStatus) {
        this.healthStatus = healthStatus;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getClassification() {
        return classification;
    }

    public void setClassification(String classification) {
        this.classification = classification;
    }

    public String getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(String dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getAcquisitionDate() {
        return acquisitionDate;
    }

    public void setAcquisitionDate(String acquisitionDate) {
        this.acquisitionDate = acquisitionDate;
    }

    public String getProductionType() {
        return productionType;
    }

    public void setProductionType(String productionType) {
        this.productionType = productionType;
    }

    public String getVaccinationStatus() {
        return vaccinationStatus;
    }

    public void setVaccinationStatus(String vaccinationStatus) {
        this.vaccinationStatus = vaccinationStatus;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getIdTag() {
        return idTag;
    }

    public void setIdTag(String idTag) {
        this.idTag = idTag;
        this.idTagNormalized = normalizeIdTag(idTag);
    }

    String getIdTagNormalized() {
        return idTagNormalized;
    }

    void setIdTagNormalized(String idTagNormalized) {
        this.idTagNormalized = idTagNormalized;
    }

    public static String normalizeIdTag(String idTag) {
        return idTag == null || idTag.isBlank() ? null : idTag.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Date getRegistrationDate() {
        return registrationDate;
    }

    public void setRegistrationDate(Date registrationDate) {
        this.registrationDate = registrationDate;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public String getCreatedByEmail() {
        return createdByEmail;
    }

    public void setCreatedByEmail(String createdByEmail) {
        this.createdByEmail = createdByEmail;
    }

    public String getUpdatedByEmail() {
        return updatedByEmail;
    }

    public void setUpdatedByEmail(String updatedByEmail) {
        this.updatedByEmail = updatedByEmail;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public Date getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Date updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Boolean getForSale() {
        return forSale;
    }

    public void setForSale(Boolean forSale) {
        this.forSale = forSale;
    }

    public Double getPrice() {
        return price;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public boolean isArchived() { return archived; }
    public void setArchived(boolean archived) { this.archived = archived; }
    public Date getArchivedAt() { return archivedAt; }
    public void setArchivedAt(Date archivedAt) { this.archivedAt = archivedAt; }
    public Date getRestoredAt() { return restoredAt; }
    public void setRestoredAt(Date restoredAt) { this.restoredAt = restoredAt; }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public void setOwnerEmail(String ownerEmail) {
        this.ownerEmail = ownerEmail;
    }

    public List<String> getPhotoUrls() {
        return photoUrls;
    }

    public void setPhotoUrls(List<String> photoUrls) {
        this.photoUrls = photoUrls == null ? new ArrayList<>() : photoUrls;
    }
}
