package com.livestock.persistence.repository;

import com.livestock.persistence.entity.NotificationEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationJpaRepository extends JpaRepository<NotificationEntity, String> {
    List<NotificationEntity> findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc(String recipientEmail);
    long countByRecipientEmailIgnoreCaseAndReadFalse(String recipientEmail);
    boolean existsByRecipientEmailIgnoreCaseAndTypeAndReadFalseAndLink(String recipientEmail, String type, String link);
}
