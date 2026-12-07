package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Upcoming and overdue expected births for the signed-in farm. */
@RestController
@RequestMapping("/api/livestock")
public class BreedingReminderController {
    private static final int REMINDER_WINDOW_DAYS = 60;
    private final BreedingRecordRepository records;
    private final LivestockRepository livestock;
    private final AuthSupport auth;
    private final NotificationSupport notifications;

    public BreedingReminderController(BreedingRecordRepository records, LivestockRepository livestock,
                                      AuthSupport auth, NotificationSupport notifications) {
        this.records = records;
        this.livestock = livestock;
        this.auth = auth;
        this.notifications = notifications;
    }

    @GetMapping("/breeding-due")
    public List<Map<String, Object>> upcoming(HttpSession session) {
        String email = auth.requireEmail(session);
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access breeding reminders");
        }
        LocalDate today = LocalDate.now();
        Map<String, Livestock> animals = new HashMap<>();
        for (Livestock animal : livestock.findAll()) {
            String owner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
            if ("ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                    || (owner != null && owner.equalsIgnoreCase(email))) {
                animals.put(animal.getId(), animal);
            }
        }
        List<BreedingRecord> all = records.findAll();
        List<Map<String, Object>> due = new ArrayList<>();
        for (BreedingRecord confirmation : all) {
            if (!BreedingRecord.PREGNANCY_CONFIRMATION.equals(confirmation.getEventType())
                    || confirmation.getExpectedBirthDate() == null || confirmation.getExpectedBirthDate().isBlank()) continue;
            Livestock dam = animals.get(confirmation.getLivestockId());
            if (dam == null) continue;
            LocalDate expected;
            try { expected = LocalDate.parse(confirmation.getExpectedBirthDate()); }
            catch (RuntimeException ignored) { continue; }
            long days = ChronoUnit.DAYS.between(today, expected);
            if (days > REMINDER_WINDOW_DAYS) continue;
            LocalDate confirmationDate;
            try { confirmationDate = LocalDate.parse(confirmation.getEventDate()); }
            catch (RuntimeException ignored) { continue; }
            boolean pregnancyEnded = all.stream().anyMatch(event -> {
                if (!Objects.equals(event.getLivestockId(), confirmation.getLivestockId())
                        || event.getEventDate() == null || event.getEventDate().isBlank()) return false;
                try {
                    LocalDate otherDate = LocalDate.parse(event.getEventDate());
                    if (BreedingRecord.MATING.equals(event.getEventType())) return otherDate.isAfter(confirmationDate);
                    boolean terminalOutcome = BreedingRecord.BIRTH.equals(event.getEventType())
                            || (BreedingRecord.PREGNANCY_OUTCOME.equals(event.getEventType())
                                && !"PREGNANT".equalsIgnoreCase(event.getOutcome()));
                    return terminalOutcome && !otherDate.isBefore(confirmationDate);
                } catch (RuntimeException ignored) { return false; }
            });
            if (pregnancyEnded) continue;
            String label = (dam.getSpecies() == null ? "Animal" : dam.getSpecies())
                    + " · " + (dam.getIdTag() == null ? dam.getId() : dam.getIdTag());
            String link = "livestockId=" + dam.getId() + "&expected=" + expected;
            String ownerEmail = dam.getCreatedByEmail() != null ? dam.getCreatedByEmail() : dam.getCreatedBy();
            notifications.notifyBreedingDue(ownerEmail, label, expected.toString(), "animals?" + link);
            Map<String, Object> item = new HashMap<>();
            item.put("livestock_id", dam.getId());
            item.put("animal", label);
            item.put("expected_birth_date", expected.toString());
            item.put("days_until_due", days);
            item.put("sire_id", confirmation.getSireId());
            item.put("link", "animals?" + link);
            due.add(item);
        }
        due.sort(Comparator.comparing(item -> (String) item.get("expected_birth_date")));
        return due;
    }
}
