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
@Table(name = "inventory_movements")
public class InventoryMovement {
    @Id
    @Column(name = "id", length = 64)
    private String id;
    @Column(name = "farm_inventory_item_id", length = 64)
    private String farmInventoryItemId;
    @Column(name = "medication_stock_id", length = 64)
    private String medicationStockId;
    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;
    @Column(name = "movement_type", nullable = false, length = 12)
    private String movementType;
    @Column(name = "quantity_delta", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantityDelta;
    @Column(name = "movement_date", nullable = false, length = 10)
    private String movementDate;
    @Column(name = "supplier", length = 255)
    private String supplier;
    @Column(name = "reference", length = 180)
    private String reference;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;
    @Column(name = "camp_reference", length = 120)
    private String campReference;
    @Column(name = "livestock_id", length = 64)
    private String livestockId;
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
    public String getFarmInventoryItemId() { return farmInventoryItemId; }
    public void setFarmInventoryItemId(String farmInventoryItemId) { this.farmInventoryItemId = farmInventoryItemId; }
    public String getMedicationStockId() { return medicationStockId; }
    public void setMedicationStockId(String medicationStockId) { this.medicationStockId = medicationStockId; }
    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }
    public String getMovementType() { return movementType; }
    public void setMovementType(String movementType) { this.movementType = movementType; }
    public BigDecimal getQuantityDelta() { return quantityDelta; }
    public void setQuantityDelta(BigDecimal quantityDelta) { this.quantityDelta = quantityDelta; }
    public String getMovementDate() { return movementDate; }
    public void setMovementDate(String movementDate) { this.movementDate = movementDate; }
    public String getSupplier() { return supplier; }
    public void setSupplier(String supplier) { this.supplier = supplier; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getCampReference() { return campReference; }
    public void setCampReference(String campReference) { this.campReference = campReference; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
