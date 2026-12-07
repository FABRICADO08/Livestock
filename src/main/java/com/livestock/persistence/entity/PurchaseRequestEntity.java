package com.livestock.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Date;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "purchase_requests")
@Getter
@Setter
@NoArgsConstructor
public class PurchaseRequestEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "livestock_id", length = 64) private String livestockId;
    @Column(name = "animal_summary", length = 500) private String animalSummary;
    @Column(name = "species", length = 120) private String species;
    @Column(name = "breed", length = 160) private String breed;
    @Column(name = "seller_email", length = 320) private String sellerEmail;
    @Column(name = "seller_name") private String sellerName;
    @Column(name = "buyer_email", length = 320) private String buyerEmail;
    @Column(name = "buyer_name") private String buyerName;
    @Column(name = "price", precision = 14, scale = 2) private BigDecimal price;
    @Column(name = "status", nullable = false, length = 32) private String status = "PENDING";
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "resolved_at") private Date resolvedAt;
    @Column(name = "resolved_by") private String resolvedBy;
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
