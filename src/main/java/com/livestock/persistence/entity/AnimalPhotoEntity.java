package com.livestock.persistence.entity;

import jakarta.persistence.Column;
import com.livestock.persistence.converter.UtcDateTimeConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.Date;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "animal_photos")
@Getter
@Setter
@NoArgsConstructor
public class AnimalPhotoEntity {
    @Id @Column(name = "id", length = 64) private String id;
    @Column(name = "livestock_id", nullable = false, length = 64) private String livestockId;
    @Column(name = "content_type", nullable = false, length = 80) private String contentType;
    @Column(name = "file_name", length = 255) private String fileName;
    @Column(name = "image_data", nullable = false, columnDefinition = "bytea") private byte[] imageData;
    @Column(name = "created_by_email", length = 320) private String createdByEmail;
    @Convert(converter = UtcDateTimeConverter.class)

    @Column(name = "created_at", nullable = false) private Date createdAt = new Date();
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
