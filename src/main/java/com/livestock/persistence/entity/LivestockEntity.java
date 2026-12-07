package com.livestock.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Date;
import java.util.ArrayList;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "livestock")
@Getter
@Setter
@NoArgsConstructor
public class LivestockEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "species", length = 120) private String species;
    @Column(name = "breed", length = 160) private String breed;
    @Column(name = "age") private Integer age;
    @Column(name = "weight") private Double weight;
    @Column(name = "health_status", length = 80) private String healthStatus;
    @Column(name = "gender", length = 32) private String gender;
    @Column(name = "classification", length = 80) private String classification;
    @Column(name = "date_of_birth", length = 32) private String dateOfBirth;
    @Column(name = "acquisition_date", length = 32) private String acquisitionDate;
    @Column(name = "production_type", length = 100) private String productionType;
    @Column(name = "vaccination_status", length = 100) private String vaccinationStatus;
    @Column(name = "location") private String location;
    @Column(name = "color_markings") private String colorMarkings;
    @Column(name = "dam_id", length = 64) private String damId;
    @Column(name = "sire_id", length = 64) private String sireId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "ownership_history", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, Object>> ownershipHistory = new ArrayList<>();
    @Column(name = "rfid_tag", length = 100) private String rfidTag;
    @Column(name = "rfid_tag_normalized", length = 100) private String rfidTagNormalized;
    @Column(name = "id_tag", length = 120) private String idTag;
    @Column(name = "id_tag_normalized", length = 120) private String idTagNormalized;
    @Column(name = "notes", columnDefinition = "text") private String notes;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "registration_date") private Date registrationDate;
    @Column(name = "created_by", length = 320) private String createdBy;
    @Column(name = "updated_by", length = 320) private String updatedBy;
    @Column(name = "created_by_email", length = 320) private String createdByEmail;
    @Column(name = "updated_by_email", length = 320) private String updatedByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "updated_at") private Date updatedAt;
    @Column(name = "for_sale") private Boolean forSale = Boolean.TRUE;
    @Column(name = "price", precision = 14, scale = 2) private BigDecimal price;
    @Column(name = "status", nullable = false, length = 32) private String status = "ACTIVE";
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "photo_urls", columnDefinition = "jsonb", nullable = false)
    private List<String> photoUrls = new ArrayList<>();
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
