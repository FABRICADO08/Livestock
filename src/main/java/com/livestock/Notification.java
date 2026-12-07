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
import java.util.Date;

/**
 * An in-app notification for a user (purchase request events, vaccination
 * reminders). Rendered in the dashboard notification bell so users stay
 * informed even when email delivery is unavailable.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    public static final String TYPE_PURCHASE_CREATED = "PURCHASE_CREATED";
    public static final String TYPE_PURCHASE_APPROVED = "PURCHASE_APPROVED";
    public static final String TYPE_PURCHASE_DECLINED = "PURCHASE_DECLINED";
    public static final String TYPE_PURCHASE_CANCELLED = "PURCHASE_CANCELLED";
    public static final String TYPE_SALE_COMPLETED = "SALE_COMPLETED";
    public static final String TYPE_VACCINATION_DUE = "VACCINATION_DUE";
    public static final String TYPE_BREEDING_DUE = "BREEDING_DUE";

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "recipient_email", nullable = false, length = 320)
    private String recipientEmail;

    @Column(name = "type", length = 80)
    private String type;

    @Column(name = "title", length = 500)
    private String title;

    @Column(name = "message", columnDefinition = "text")
    private String message;

    @Column(name = "link", columnDefinition = "text")
    private String link;

    @Column(name = "read_flag", nullable = false)
    private boolean read = false;

    @Convert(converter = UtcDateTimeConverter.class)

    @Column(name = "created_at")
    private Date createdAt = new Date();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public void setRecipientEmail(String recipientEmail) {
        this.recipientEmail = recipientEmail;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getLink() {
        return link;
    }

    public void setLink(String link) {
        this.link = link;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }
    @PrePersist
    void assignIdWhenMissing() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
