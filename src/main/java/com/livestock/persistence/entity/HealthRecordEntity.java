package com.livestock.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.Date;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "health_records")
@Getter
@Setter
@NoArgsConstructor
public class HealthRecordEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "livestock_id", nullable = false, length = 64) private String livestockId;
    @Column(name = "type", length = 80) private String type;
    @Column(name = "record_date", length = 32) private String recordDate;
    @Column(name = "vet") private String vet;
    @Column(name = "notes", columnDefinition = "text") private String notes;
    @Column(name = "next_due_date", length = 32) private String nextDueDate;
    @Column(name = "created_by_email", length = 320) private String createdByEmail;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt = new Date();
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
