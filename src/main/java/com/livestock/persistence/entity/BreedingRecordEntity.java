package com.livestock.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.Date;
import java.util.ArrayList;
import java.util.UUID;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "breeding_records")
@Getter
@Setter
@NoArgsConstructor
public class BreedingRecordEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "livestock_id", nullable = false, length = 64) private String livestockId;
    @Column(name = "event_type", nullable = false, length = 40) private String eventType;
    @Column(name = "event_date", nullable = false, length = 32) private String eventDate;
    @Column(name = "expected_birth_date", length = 32) private String expectedBirthDate;
    @Column(name = "sire_id", length = 64) private String sireId;
    @Column(name = "outcome", length = 40) private String outcome;
    @Column(name = "notes", columnDefinition = "text") private String notes;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "offspring_ids", columnDefinition = "jsonb", nullable = false)
    private List<String> offspringIds = new ArrayList<>();
    @Column(name = "created_by_email", length = 320) private String createdByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "updated_at") private Date updatedAt;
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
