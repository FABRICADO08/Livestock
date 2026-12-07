package com.livestock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Date;
import lombok.Getter;
import lombok.Setter;

/**
 * A buyer's request to buy an animal. Requests start PENDING and are approved
 * or declined by the seller (record owner) or an admin.
 */
@Getter
@Setter
@Entity
@Table(name = "purchase_requests")
public class PurchaseRequest {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_DECLINED = "DECLINED";

    @Id
    private String id;

    @JsonProperty("livestock_id")
    @Column(name = "livestock_id")
    private String livestockId;

    // Denormalized snapshot so requests stay readable even if the animal
    // record changes later.
    @Column(name = "animal_summary")
    private String animalSummary;

    // Species/breed snapshot used in notification emails.
    private String species;
    private String breed;

    @JsonProperty("seller_email")
    @Column(name = "seller_email")
    private String sellerEmail;

    @Column(name = "seller_name")
    private String sellerName;

    @JsonProperty("buyer_email")
    @Column(name = "buyer_email")
    private String buyerEmail;

    @Column(name = "buyer_name")
    private String buyerName;

    // The price the buyer offered; falls back to the asking price.
    private Double price;

    // PENDING, APPROVED or DECLINED
    private String status = STATUS_PENDING;

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at")
    private Date createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "resolved_at")
    private Date resolvedAt;

    @JsonProperty("resolved_by")
    @Column(name = "resolved_by")
    private String resolvedBy;


    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
