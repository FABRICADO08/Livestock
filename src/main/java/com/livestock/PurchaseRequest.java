package com.livestock;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Date;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * A buyer's request to buy an animal. Requests start PENDING and are approved
 * or declined by the seller (record owner) or an admin.
 */
@Getter
@Setter
@Document(collection = "purchase_requests")
public class PurchaseRequest {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_DECLINED = "DECLINED";

    @Id
    private String id;

    @JsonProperty("livestock_id")
    @Field("livestock_id")
    private String livestockId;

    // Denormalized snapshot so requests stay readable even if the animal
    // record changes later.
    @Field("animal_summary")
    private String animalSummary;

    // Species/breed snapshot used in notification emails.
    private String species;
    private String breed;

    @JsonProperty("seller_email")
    @Field("seller_email")
    private String sellerEmail;

    @Field("seller_name")
    private String sellerName;

    @JsonProperty("buyer_email")
    @Field("buyer_email")
    private String buyerEmail;

    @Field("buyer_name")
    private String buyerName;

    // The price the buyer offered; falls back to the asking price.
    private Double price;

    // PENDING, APPROVED or DECLINED
    private String status = STATUS_PENDING;

    @Field("created_at")
    private Date createdAt;

    @Field("resolved_at")
    private Date resolvedAt;

    @JsonProperty("resolved_by")
    @Field("resolved_by")
    private String resolvedBy;


}
