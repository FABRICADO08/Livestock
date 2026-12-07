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
    @Column(name = "id", length = 64)
    private String id;

    @JsonProperty("livestock_id")
    @Column(name = "livestock_id", length = 64)
    private String livestockId;

    // Denormalized snapshot so requests stay readable even if the animal
    // record changes later.
    @Column(name = "animal_summary", length = 500)
    private String animalSummary;

    // Species/breed snapshot used in notification emails.
    @Column(name = "species", length = 120)
    private String species;
    @Column(name = "breed", length = 160)
    private String breed;

    @JsonProperty("seller_email")
    @Column(name = "seller_email", length = 320)
    private String sellerEmail;

    @Column(name = "seller_name", length = 255)
    private String sellerName;

    @JsonProperty("buyer_email")
    @Column(name = "buyer_email", length = 320)
    private String buyerEmail;

    @Column(name = "buyer_name", length = 255)
    private String buyerName;

    // The price the buyer offered; falls back to the asking price.
    @Column(name = "price")
    private Double price;

    // PENDING, APPROVED or DECLINED
    @Column(name = "status", nullable = false, length = 32)
    private String status = STATUS_PENDING;

    @Convert(converter = UtcDateTimeConverter.class)

    @Column(name = "created_at")
    private Date createdAt;

    @Convert(converter = UtcDateTimeConverter.class)

    @Column(name = "resolved_at")
    private Date resolvedAt;

    @JsonProperty("resolved_by")
    @Column(name = "resolved_by", length = 255)
    private String resolvedBy;


    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
