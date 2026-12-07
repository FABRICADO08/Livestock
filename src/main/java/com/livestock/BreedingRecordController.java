package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Breeding and reproduction events scoped to an owned animal. */
@RestController
@RequestMapping("/api/livestock/{livestockId}/breeding-records")
public class BreedingRecordController {
    private final BreedingRecordRepository records;
    private final LivestockRepository livestock;
    private final AuthSupport auth;

    public BreedingRecordController(BreedingRecordRepository records, LivestockRepository livestock, AuthSupport auth) {
        this.records = records;
        this.livestock = livestock;
        this.auth = auth;
    }

    @GetMapping({"", "/"})
    public List<Map<String, Object>> list(@PathVariable String livestockId, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        requireOwnedAnimal(livestockId, session, email);
        return records.findByLivestockId(livestockId).stream()
                .sorted(Comparator.comparing(BreedingRecord::getEventDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toJson).toList();
    }

    @PostMapping({"", "/"})
    public Map<String, Object> create(@PathVariable String livestockId,
                                      @RequestBody BreedingRecord record, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock dam = requireOwnedAnimal(livestockId, session, email);
        validate(record, dam, session, email);

        record.setId(null);
        record.setLivestockId(dam.getId());
        record.setCreatedByEmail(email);
        record.setCreatedAt(new Date());
        record.setUpdatedAt(new Date());

        if (BreedingRecord.BIRTH.equals(record.getEventType())) {
            linkOffspring(record, dam, session, email);
        }
        records.save(record);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "success");
        response.put("message", "Breeding event saved");
        response.put("record", toJson(record));
        return response;
    }

    @DeleteMapping("/{recordId}")
    public Map<String, Object> delete(@PathVariable String livestockId, @PathVariable String recordId,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        requireOwnedAnimal(livestockId, session, email);
        BreedingRecord record = records.findById(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Breeding record not found"));
        if (!livestockId.equals(record.getLivestockId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Breeding record not found for this animal");
        }
        records.delete(record);
        return Map.of("status", "success", "message", "Breeding record deleted");
    }

    private void validate(BreedingRecord record, Livestock dam, HttpSession session, String email) {
        if (record == null) throw bad("A breeding event is required");
        String type = upper(record.getEventType());
        if (!List.of(BreedingRecord.HEAT, BreedingRecord.MATING, BreedingRecord.PREGNANCY_CONFIRMATION,
                BreedingRecord.PREGNANCY_OUTCOME, BreedingRecord.BIRTH).contains(type)) {
            throw bad("Event type must be HEAT, MATING, PREGNANCY_CONFIRMATION, PREGNANCY_OUTCOME or BIRTH");
        }
        record.setEventType(type);
        LocalDate eventDate = parseDate(record.getEventDate(), "A valid event date (YYYY-MM-DD) is required");
        if (eventDate.isAfter(LocalDate.now())) throw bad("Event date cannot be in the future");

        record.setEventDate(eventDate.toString());
        List<BreedingRecord> previous = records.findByLivestockId(dam.getId());
        if (BreedingRecord.PREGNANCY_CONFIRMATION.equals(type)
                && (record.getExpectedBirthDate() == null || record.getExpectedBirthDate().isBlank())) {
            throw bad("Expected birth date is required for pregnancy confirmation");
        }
        if (record.getExpectedBirthDate() != null && !record.getExpectedBirthDate().isBlank()) {
            record.setExpectedBirthDate(parseDate(record.getExpectedBirthDate(),
                    "Expected birth date must be YYYY-MM-DD").toString());
        }
        if (record.getSireId() == null || record.getSireId().isBlank()) {
            previous.stream()
                    .filter(event -> (BreedingRecord.MATING.equals(event.getEventType())
                            || BreedingRecord.PREGNANCY_CONFIRMATION.equals(event.getEventType()))
                            && event.getEventDate() != null && !event.getEventDate().isBlank()
                            && !parseDate(event.getEventDate(), "Existing breeding record has an invalid date").isAfter(eventDate)
                            && event.getSireId() != null && !event.getSireId().isBlank())
                    .max(Comparator.comparing(BreedingRecord::getEventDate,
                            Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(BreedingRecord::getSireId).ifPresent(record::setSireId);
        }
        if (!"FEMALE".equalsIgnoreCase(dam.getGender())) {
            throw bad("Breeding records must be attached to a female animal (dam)");
        }
        requireParentBornBefore(dam, eventDate, "dam");
        if (record.getSireId() != null && !record.getSireId().isBlank()) {
            Livestock sire = requireRelatedAnimal(record.getSireId(), dam, "Male", session, email, "sire");
            if (sire.getId().equals(dam.getId())) throw bad("Dam and sire must be different animals");
            requireParentBornBefore(sire, eventDate, "sire");
            record.setSireId(sire.getId());
        } else {
            record.setSireId(null);
        }
        if (BreedingRecord.MATING.equals(type) && record.getSireId() == null) {
            throw bad("Select a sire animal when recording a mating event");
        }

        LocalDate latestMating = latestDateOnOrBefore(previous, BreedingRecord.MATING, eventDate);
        LocalDate latestConfirmation = latestDateOnOrBefore(previous, BreedingRecord.PREGNANCY_CONFIRMATION, eventDate);
        if (BreedingRecord.PREGNANCY_CONFIRMATION.equals(type) && latestMating == null) {
            throw bad("Record a mating event before confirming or completing a pregnancy");
        }
        if ((BreedingRecord.BIRTH.equals(type) || BreedingRecord.PREGNANCY_OUTCOME.equals(type))
                && (latestMating == null || latestConfirmation == null)) {
            throw bad("Record a mating event and pregnancy confirmation before recording its outcome or birth");
        }
        if ((BreedingRecord.BIRTH.equals(type) || BreedingRecord.PREGNANCY_OUTCOME.equals(type))
                && latestMating.isAfter(latestConfirmation)) {
            throw bad("Record pregnancy confirmation after the latest mating event before recording its outcome or birth");
        }

        if (record.getExpectedBirthDate() != null && !record.getExpectedBirthDate().isBlank()) {
            LocalDate expected = parseDate(record.getExpectedBirthDate(), "Expected birth date must be YYYY-MM-DD");
            if (!BreedingRecord.PREGNANCY_CONFIRMATION.equals(type)) {
                throw bad("Expected birth date can only be set on pregnancy confirmation");
            }
            if (!expected.isAfter(eventDate)) throw bad("Expected birth date must be after confirmation date");
        }
        if (BreedingRecord.PREGNANCY_OUTCOME.equals(type)) {
            String outcome = upper(record.getOutcome());
            if (!List.of("PREGNANT", "ABORTED", "STILLBORN", "COMPLICATION", "OTHER").contains(outcome)) {
                throw bad("Pregnancy outcome must be PREGNANT, ABORTED, STILLBORN, COMPLICATION or OTHER");
            }
            record.setOutcome(outcome);
        }
        if (BreedingRecord.BIRTH.equals(type)) {
            if (record.getOffspringIds() == null || record.getOffspringIds().isEmpty()) {
                throw bad("Select at least one registered offspring for this birth");
            }
            if (record.getOffspringIds().stream().anyMatch(Objects::isNull)
                    || record.getOffspringIds().stream().distinct().count() != record.getOffspringIds().size()) {
                throw bad("Offspring list contains an invalid or duplicate animal");
            }
            if (record.getOffspringIds().contains(dam.getId())) throw bad("A dam cannot be registered as her own offspring");
        } else if (record.getOffspringIds() != null && !record.getOffspringIds().isEmpty()) {
            throw bad("Offspring can only be linked on a birth event");
        }
    }

    private void linkOffspring(BreedingRecord record, Livestock dam, HttpSession session, String email) {
        LocalDate birthDate = LocalDate.parse(record.getEventDate());
        requireParentBornBefore(dam, birthDate, "dam");
        if (record.getSireId() != null) {
            Livestock sire = livestock.findById(record.getSireId())
                    .orElseThrow(() -> bad("Selected sire was not found"));
            requireParentBornBefore(sire, birthDate, "sire");
        }
        for (String offspringId : record.getOffspringIds()) {
            Livestock child = requireRelatedAnimal(offspringId, dam, null, session, email, "offspring");
            if (child.getId().equals(dam.getId()) || child.getId().equals(record.getSireId())) {
                throw bad("A parent cannot be linked as its own offspring");
            }
            if (child.getDateOfBirth() == null || !child.getDateOfBirth().equals(record.getEventDate())) {
                throw bad("Each offspring date of birth must match the recorded birth date");
            }
            if (child.getDamId() != null && !dam.getId().equals(child.getDamId())) {
                throw bad("Offspring is already linked to a different dam");
            }
            if (record.getSireId() != null && child.getSireId() != null
                    && !record.getSireId().equals(child.getSireId())) {
                throw bad("Offspring is already linked to a different sire");
            }
            child.setDamId(dam.getId());
            if (record.getSireId() != null) child.setSireId(record.getSireId());
            child.setUpdatedBy(email);
            child.setUpdatedByEmail(email);
            child.setUpdatedAt(new Date());
            livestock.save(child);
        }
    }

    private void requireParentBornBefore(Livestock parent, LocalDate eventDate, String relation) {
        if (parent.getDateOfBirth() == null || parent.getDateOfBirth().isBlank()) return;
        LocalDate parentBirth = parseDate(parent.getDateOfBirth(), "The selected " + relation + " has an invalid date of birth");
        if (!parentBirth.isBefore(eventDate)) {
            throw bad("The selected " + relation + " must be born before the recorded event");
        }
    }

    private Livestock requireRelatedAnimal(String id, Livestock dam, String gender, HttpSession session,
                                           String email, String relation) {
        Livestock related = livestock.findById(id)
                .orElseThrow(() -> bad("Selected " + relation + " was not found"));
        String role = auth.currentUserRole(session);
        String owner = related.getCreatedByEmail() != null ? related.getCreatedByEmail() : related.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role) && (owner == null || !owner.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only link animals from your own herd");
        }
        if (dam.getSpecies() == null || related.getSpecies() == null
                || !dam.getSpecies().equalsIgnoreCase(related.getSpecies())) {
            throw bad("The " + relation + " must be the same species");
        }
        if (gender != null && (related.getGender() == null || !gender.equalsIgnoreCase(related.getGender()))) {
            throw bad("The selected " + relation + " must be " + gender.toLowerCase());
        }
        return related;
    }

    private Livestock requireOwnedAnimal(String id, HttpSession session, String email) {
        Livestock animal = livestock.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String role = auth.currentUserRole(session);
        String owner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role) && (owner == null || !owner.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage breeding records for your own animals");
        }
        return animal;
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage breeding records");
        }
    }

    private LocalDate latestDateOnOrBefore(List<BreedingRecord> events, String type, LocalDate cutoff) {
        return events.stream().filter(e -> type.equals(e.getEventType()))
                .map(BreedingRecord::getEventDate).filter(value -> value != null && !value.isBlank())
                .map(value -> parseDate(value, "Existing breeding record has an invalid date"))
                .filter(date -> !date.isAfter(cutoff))
                .max(Comparator.naturalOrder()).orElse(null);
    }

    private LocalDate parseDate(String value, String message) {
        try { return LocalDate.parse(value == null ? "" : value.trim()); }
        catch (DateTimeParseException ex) { throw bad(message); }
    }

    private String upper(String value) { return value == null ? "" : value.trim().toUpperCase(); }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }

    private Map<String, Object> toJson(BreedingRecord record) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", record.getId());
        json.put("livestock_id", record.getLivestockId());
        json.put("event_type", record.getEventType());
        json.put("event_date", record.getEventDate());
        json.put("expected_birth_date", record.getExpectedBirthDate());
        json.put("sire_id", record.getSireId());
        json.put("outcome", record.getOutcome());
        json.put("offspring_ids", record.getOffspringIds());
        json.put("notes", record.getNotes());
        json.put("created_by_email", record.getCreatedByEmail());
        json.put("created_at", record.getCreatedAt());
        json.put("updated_at", record.getUpdatedAt());
        return json;
    }
}
