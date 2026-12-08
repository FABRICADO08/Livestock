package com.livestock;

import java.util.Date;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Creates in-app notifications. Failures are logged and never break the
 * surrounding workflow (mirrors EmailSupport's best-effort behaviour) so a
 * notification problem can never block a purchase or health record.
 */
@Component
public class NotificationSupport {

    private static final Logger log = LoggerFactory.getLogger(NotificationSupport.class);

    private final NotificationRepository notificationRepository;

    public NotificationSupport(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /** Stores a notification for a single recipient; no-op on blank email. */
    public void notify(String recipientEmail, String type, String title, String message, String link) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return;
        }
        try {
            Notification notification = new Notification();
            notification.setRecipientEmail(recipientEmail.trim().toLowerCase());
            notification.setType(type);
            notification.setTitle(title);
            notification.setMessage(message);
            notification.setLink(link);
            notification.setCreatedAt(new Date());
            notificationRepository.save(notification);
        } catch (Exception e) {
            log.warn("Could not store notification for {}: {}", recipientEmail, e.getMessage());
        }
    }

    /**
     * Stores a vaccination reminder for the owner unless an unread reminder
     * for the same animal already exists (avoids duplicating reminders).
     */
    public void notifyVaccinationDue(String recipientEmail, String animalSummary, String link) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return;
        }
        try {
            boolean exists = notificationRepository.existsByRecipientEmailIgnoreCaseAndTypeAndReadFalseAndLink(
                    recipientEmail.trim(), Notification.TYPE_VACCINATION_DUE, link);
            if (exists) {
                return;
            }
            notify(recipientEmail, Notification.TYPE_VACCINATION_DUE,
                    "Vaccination due: " + animalSummary,
                    "A vaccination for " + animalSummary + " is due or overdue.",
                    link);
        } catch (Exception e) {
            log.warn("Could not store vaccination reminder for {}: {}", recipientEmail, e.getMessage());
        }
    }

    /** Stores a deduplicated reminder for any health task with a due date. */
    public void notifyHealthTaskDue(String recipientEmail, String animalSummary, String taskType, String link) {
        if (recipientEmail == null || recipientEmail.isBlank()) return;
        try {
            boolean exists = notificationRepository.existsByRecipientEmailIgnoreCaseAndTypeAndReadFalseAndLink(
                    recipientEmail.trim(), Notification.TYPE_VACCINATION_DUE, link);
            if (!exists) {
                String label = taskType == null || taskType.isBlank() ? "Health task" : taskType;
                notify(recipientEmail, Notification.TYPE_VACCINATION_DUE,
                        label + " due: " + animalSummary,
                        label + " for " + animalSummary + " is due or overdue.",
                        link);
            }
        } catch (Exception e) {
            log.warn("Could not store health task reminder for {}: {}", recipientEmail, e.getMessage());
        }
    }

    /** Stores one unread expected-birth reminder per animal and expected date. */
    public void notifyBreedingDue(String recipientEmail, String animalSummary, String expectedDate, String link) {
        if (recipientEmail == null || recipientEmail.isBlank()) return;
        try {
            boolean exists = notificationRepository.existsByRecipientEmailIgnoreCaseAndTypeAndReadFalseAndLink(
                    recipientEmail.trim(), Notification.TYPE_BREEDING_DUE, link);
            if (!exists) {
                notify(recipientEmail, Notification.TYPE_BREEDING_DUE,
                        "Expected birth approaching: " + animalSummary,
                        "An expected birth is scheduled for " + expectedDate + " for " + animalSummary + ".",
                        link);
            }
        } catch (Exception e) {
            log.warn("Could not store breeding reminder for {}: {}", recipientEmail, e.getMessage());
        }
    }
}
