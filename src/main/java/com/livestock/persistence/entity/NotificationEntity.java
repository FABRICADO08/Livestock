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
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
public class NotificationEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "recipient_email", nullable = false, length = 320) private String recipientEmail;
    @Column(name = "type", length = 80) private String type;
    @Column(name = "title", length = 500) private String title;
    @Column(name = "message", columnDefinition = "text") private String message;
    @Column(name = "link", columnDefinition = "text") private String link;
    @Column(name = "read_flag", nullable = false) private boolean read;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at", nullable = false) private Date createdAt = new Date();
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
