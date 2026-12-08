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
@Table(name = "farm_inventory_items")
public class FarmInventoryItem {
    @Id
    @Column(name = "id", length = 64)
    private String id;
    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;
    @Column(name = "item_type", nullable = false, length = 20)
    private String itemType;
    @Column(name = "name", nullable = false, length = 180)
    private String name;
    @Column(name = "batch_number", length = 100)
    private String batchNumber;
    @Column(name = "unit", nullable = false, length = 32)
    private String unit;
    @Column(name = "reorder_level", nullable = false, precision = 14, scale = 3)
    private BigDecimal reorderLevel = BigDecimal.ZERO.setScale(3);
    @Column(name = "supplier", length = 255)
    private String supplier;
    @Column(name = "expiry_date", length = 10)
    private String expiryDate;
    @Column(name = "active", nullable = false)
    private boolean active = true;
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
    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }
    public String getItemType() { return itemType; }
    public void setItemType(String itemType) { this.itemType = itemType; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBatchNumber() { return batchNumber; }
    public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getReorderLevel() { return reorderLevel; }
    public void setReorderLevel(BigDecimal reorderLevel) { this.reorderLevel = reorderLevel; }
    public String getSupplier() { return supplier; }
    public void setSupplier(String supplier) { this.supplier = supplier; }
    public String getExpiryDate() { return expiryDate; }
    public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
