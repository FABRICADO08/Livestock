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
import java.util.Map;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "weight_records")
@Getter
@Setter
@NoArgsConstructor
public class WeightRecordEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "livestock_id", nullable = false, length = 64) private String livestockId;
    @Column(name = "weight") private Double weight;
    @Column(name = "unit", length = 12) private String unit = "kg";
    @Column(name = "weight_kg") private Double weightKg;
    @Column(name = "measured_at", length = 32) private String measuredAt;
    @Column(name = "notes", columnDefinition = "text") private String notes;
    @Column(name = "source", length = 120) private String source;
    @Column(name = "created_by_email", length = 320) private String createdByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt;
    @Column(name = "updated_by_email", length = 320) private String updatedByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "updated_at") private Date updatedAt;
    @Column(name = "deleted", nullable = false) private Boolean deleted = false;
    @Column(name = "deleted_by_email", length = 320) private String deletedByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "deleted_at") private Date deletedAt;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "change_history", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, Object>> changeHistory = new ArrayList<>();
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
