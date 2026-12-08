package com.livestock;

import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.Date;
import java.util.UUID;

@Entity
@Table(name = "animal_valuations")
public class AnimalValuation {
    @Id
    @Column(name = "id", length = 64)
    private String id;
    @Column(name = "livestock_id", nullable = false, length = 64)
    private String livestockId;
    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;
    @Column(name = "estimated_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal estimatedValue;
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "ZAR";
    @Column(name = "valuation_date", nullable = false, length = 10)
    private String valuationDate;
    @Column(name = "source", nullable = false, length = 180)
    private String source;
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at", nullable = false)
    private Date createdAt;
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at", nullable = false)
    private Date updatedAt;
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    void prePersist() {
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        Date now = new Date();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }
    @PreUpdate
    void preUpdate() { updatedAt = new Date(); }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }
    public BigDecimal getEstimatedValue() { return estimatedValue; }
    public void setEstimatedValue(BigDecimal estimatedValue) { this.estimatedValue = estimatedValue; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getValuationDate() { return valuationDate; }
    public void setValuationDate(String valuationDate) { this.valuationDate = valuationDate; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
