package com.livestock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "medication_treatments")
public class MedicationTreatment {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "health_record_id", nullable = false, length = 64) private String healthRecordId;
    @Column(name = "product_id", nullable = false, length = 64) private String productId;
    @Column(name = "livestock_id", nullable = false, length = 64) private String livestockId;
    @Column(name = "owner_email", nullable = false, length = 320) private String ownerEmail;
    @Column(name = "quantity_used", nullable = false, precision = 14, scale = 3) private BigDecimal quantityUsed;
    @Column(name = "meat_withdrawal_days", nullable = false) private Integer meatWithdrawalDays;
    @Column(name = "milk_withdrawal_days", nullable = false) private Integer milkWithdrawalDays;
    @Column(name = "meat_release_date", nullable = false, length = 10) private String meatReleaseDate;
    @Column(name = "milk_release_date", nullable = false, length = 10) private String milkReleaseDate;

    @PrePersist void assignId() { if (id == null || id.isBlank()) id = UUID.randomUUID().toString(); }
    public String getId() { return id; }
    public void setId(String value) { id = value; }
    public String getHealthRecordId() { return healthRecordId; }
    public void setHealthRecordId(String value) { healthRecordId = value; }
    public String getProductId() { return productId; }
    public void setProductId(String value) { productId = value; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String value) { livestockId = value; }
    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String value) { ownerEmail = value; }
    public BigDecimal getQuantityUsed() { return quantityUsed; }
    public void setQuantityUsed(BigDecimal value) { quantityUsed = value; }
    public Integer getMeatWithdrawalDays() { return meatWithdrawalDays; }
    public void setMeatWithdrawalDays(Integer value) { meatWithdrawalDays = value; }
    public Integer getMilkWithdrawalDays() { return milkWithdrawalDays; }
    public void setMilkWithdrawalDays(Integer value) { milkWithdrawalDays = value; }
    public String getMeatReleaseDate() { return meatReleaseDate; }
    public void setMeatReleaseDate(String value) { meatReleaseDate = value; }
    public String getMilkReleaseDate() { return milkReleaseDate; }
    public void setMilkReleaseDate(String value) { milkReleaseDate = value; }
}
