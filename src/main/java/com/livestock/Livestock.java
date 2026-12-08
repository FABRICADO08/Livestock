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
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "livestock")
public class Livestock {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "species", length = 120)
    private String species;
    @Column(name = "breed", length = 160)
    private String breed;
    private Integer age;
    private Double weight;

    @JsonProperty("health_status")
    @Column(name = "health_status")
    private String healthStatus;

    @Column(name = "gender", length = 32)
    private String gender;
    @Column(name = "classification", length = 80)
    private String classification;

    @JsonProperty("date_of_birth")
    @Column(name = "date_of_birth", length = 32)
    private String dateOfBirth;

    @JsonProperty("acquisition_date")
    @Column(name = "acquisition_date", length = 32)
    private String acquisitionDate;

    @JsonProperty("production_type")
    @Column(name = "production_type", length = 100)
    private String productionType;

    @JsonProperty("vaccination_status")
    @Column(name = "vaccination_status", length = 100)
    private String vaccinationStatus;

    @Column(name = "location", length = 255)
    private String location;

    @JsonProperty("color_markings")
    @Column(name = "color_markings", length = 255)
    private String colorMarkings;

    @JsonProperty("dam_id")
    @Column(name = "dam_id", length = 64)
    private String damId;

    @JsonProperty("sire_id")
    @Column(name = "sire_id", length = 64)
    private String sireId;

    @JsonProperty("ownership_history")
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ownership_history", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, Object>> ownershipHistory = new ArrayList<>();

    @JsonProperty("rfid_tag")
    @Column(name = "rfid_tag", length = 100)
    private String rfidTag;

    @Column(name = "rfid_tag_normalized", length = 100)
    private String rfidTagNormalized;

    @JsonProperty("id_tag")
    @Column(name = "id_tag", length = 120)
    private String idTag;

    @Column(name = "id_tag_normalized", length = 120)
    private String idTagNormalized;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @JsonProperty("registration_date")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "registration_date")
    private Date registrationDate;

    @JsonAlias("created_by")
    @Column(name = "created_by", length = 320)
    private String createdBy;

    @JsonAlias("updated_by")
    @Column(name = "updated_by", length = 320)
    private String updatedBy;

    @JsonAlias("created_by_email")
    @Column(name = "created_by_email", length = 320)
    private String createdByEmail;

    @JsonAlias("updated_by_email")
    @Column(name = "updated_by_email", length = 320)
    private String updatedByEmail;

    @JsonAlias("created_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at")
    private Date createdAt;

    @JsonAlias("updated_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at")
    private Date updatedAt;

    @JsonProperty("for_sale")
    @Column(name = "for_sale")
    private Boolean forSale = Boolean.TRUE;

    @JsonProperty("price")
    @Column(name = "price")
    private Double price;

    // Lifecycle status: ACTIVE (default), SOLD or DEAD. SOLD/DEAD are excluded
    // from the main animal lists.
    @JsonAlias("status")
    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    // Photos uploaded for this animal; each entry is a URL served by
    // PhotoController (/api/livestock/photos/{id}).
    @JsonProperty("photo_urls")
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "photo_urls", columnDefinition = "jsonb", nullable = false)
    private List<String> photoUrls = new ArrayList<>();

    // Transient input used by admins to assign a record to a seller (USER) on
    // create/update. Never persisted - ownership is stored via created_by_email.
    @JsonProperty("owner_email")
    @Transient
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

    public String getColorMarkings() { return colorMarkings; }
    public void setColorMarkings(String colorMarkings) { this.colorMarkings = colorMarkings; }

    public String getDamId() { return damId; }
    public void setDamId(String damId) { this.damId = blankToNull(damId); }

    public String getSireId() { return sireId; }
    public void setSireId(String sireId) { this.sireId = blankToNull(sireId); }

    public List<Map<String, Object>> getOwnershipHistory() { return ownershipHistory; }
    public void setOwnershipHistory(List<Map<String, Object>> ownershipHistory) {
        this.ownershipHistory = ownershipHistory == null ? new ArrayList<>() : ownershipHistory;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
