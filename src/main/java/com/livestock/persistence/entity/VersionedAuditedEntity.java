package com.livestock.persistence.entity;

import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;
import java.util.Date;
import java.util.UUID;

/**
 * Shared persistence lifecycle for versioned farm financial records.
 *
 * Centralizes identifier creation, UTC timestamp conversion, optimistic
 * locking, and audit timestamp maintenance without introducing a new table.
 */
@MappedSuperclass
public abstract class VersionedAuditedEntity {
    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "created_at", nullable = false)
    private Date createdAt;

    @Convert(converter = UtcDateTimeConverter.class)
    @Column(name = "updated_at", nullable = false)
    private Date updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    void initializeAuditFields() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        Date now = new Date();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void refreshUpdatedAt() {
        updatedAt = new Date();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
