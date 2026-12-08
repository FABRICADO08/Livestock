package com.livestock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import com.livestock.persistence.entity.VersionedAuditedEntity;
import java.math.BigDecimal;

@Entity
@Table(name = "farm_transactions")
public class FarmTransaction extends VersionedAuditedEntity {
    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;

    @Column(name = "transaction_type", nullable = false, length = 10)
    private String type;

    @Column(name = "transaction_date", nullable = false, length = 10)
    private String transactionDate;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "ZAR";

    @Column(name = "category", nullable = false, length = 80)
    private String category;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "payment_method", length = 80)
    private String paymentMethod;

    @Column(name = "livestock_id", length = 64)
    private String livestockId;

    @Column(name = "supplier", length = 180)
    private String supplier;

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTransactionDate() { return transactionDate; }
    public void setTransactionDate(String transactionDate) { this.transactionDate = transactionDate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getLivestockId() { return livestockId; }
    public void setLivestockId(String livestockId) { this.livestockId = livestockId; }
    public String getSupplier() { return supplier; }
    public void setSupplier(String supplier) { this.supplier = supplier; }
}
