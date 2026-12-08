package com.livestock;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.Date;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "medication_stock")
public class MedicationStock {
    @Id
    @Column(name = "id", length = 64)
    private String id;

    @JsonProperty("product_name")
    @Column(name = "product_name", nullable = false, length = 180)
    private String productName;

    @JsonProperty("batch_number")
    @Column(name = "batch_number", nullable = false, length = 100)
    private String batchNumber;

    @Column(name = "quantity", nullable = false)
    private double quantity;

    @Column(name = "unit", nullable = false, length = 32)
    private String unit;

    @JsonProperty("expiry_date")
    @Column(name = "expiry_date", nullable = false, length = 10)
    private String expiryDate;

    @Column(name = "supplier", length = 255)
    private String supplier;

    @JsonProperty("low_stock_threshold")
    @Column(name = "low_stock_threshold", nullable = false)
    private double lowStockThreshold;

    @JsonProperty("owner_email")
    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;

    @JsonProperty("created_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at", nullable = false)
    private Date createdAt;

    @JsonProperty("updated_at")
    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at", nullable = false)
    private Date updatedAt;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = new Date();
        updatedAt = new Date();
    }

    @PreUpdate
    void beforeUpdate() { updatedAt = new Date(); }
}
