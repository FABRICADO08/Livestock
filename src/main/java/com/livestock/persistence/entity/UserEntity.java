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
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class UserEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "email", nullable = false, length = 320) private String email;
    @Column(name = "name") private String name;
    @Column(name = "phone", length = 80) private String phone;
    @Column(name = "google_id") private String googleId;
    @Column(name = "role", nullable = false, length = 32) private String role = "USER";
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "created_at") private Date createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)

    @Column(name = "last_login") private Date lastLogin;
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
