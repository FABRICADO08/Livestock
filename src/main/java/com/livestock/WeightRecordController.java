package com.livestock;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Owner-scoped CRUD for dated animal weight measurements. */
@RestController
@RequestMapping("/api/livestock/{livestockId}/weights")
public class WeightRecordController {

    private static final double MIN_WEIGHT_KG = 0.1d;
    private static final double MAX_WEIGHT_KG = 2500d;
    private static final double LB_TO_KG = 0.45359237d;

    private final WeightRecordRepository weightRecordRepository;
    private final LivestockRepository livestockRepository;
    private final AuthSupport auth;
    private final MongoTemplate mongoTemplate;

    public WeightRecordController(WeightRecordRepository weightRecordRepository,
                                  LivestockRepository livestockRepository,
                                  AuthSupport auth,
                                  MongoTemplate mongoTemplate) {
        this.weightRecordRepository = weightRecordRepository;
        this.livestockRepository = livestockRepository;
        this.auth = auth;
        this.mongoTemplate = mongoTemplate;
    }

    @GetMapping({"", "/"})
    public List<Map<String, Object>> list(@PathVariable("livestockId") String livestockId,
                                          HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        requireOwnedAnimal(livestockId, session, email);
        return weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(livestockId)
                .stream()
                .sorted(Comparator.comparing(WeightRecord::getMeasuredAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toJson)
                .toList();
    }

    @PostMapping({"", "/"})
    public Map<String, Object> create(@PathVariable("livestockId") String livestockId,
                                      @RequestBody WeightRecord input,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);
        validate(input);

        WeightRecord record = new WeightRecord();
        record.setLivestockId(animal.getId());
        record.setWeight(input.getWeight());
        record.setUnit(input.getUnit());
        record.setWeightKg(toKilograms(input.getWeight(), input.getUnit()));
        record.setMeasuredAt(input.getMeasuredAt().trim());
        record.setNotes(blankToNull(input.getNotes()));
        record.setSource(blankToNull(input.getSource()));
        record.setCreatedByEmail(email);
        record.setCreatedAt(new Date());
        weightRecordRepository.save(record);
        refreshAnimalWeight(animal);
        return Map.of("status", "success", "message", "Weight measurement saved", "record", toJson(record));
    }

    @PutMapping("/{recordId}")
    public Map<String, Object> update(@PathVariable("livestockId") String livestockId,
                                      @PathVariable("recordId") String recordId,
                                      @RequestBody WeightRecord input,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);
        WeightRecord record = requireRecord(livestockId, recordId);
        validate(input);

        Map<String, Object> change = new LinkedHashMap<>();
        change.put("action", "UPDATED");
        change.put("changed_at", new Date());
        change.put("changed_by_email", email);
        change.put("previous_weight", record.getWeight());
        change.put("previous_unit", record.getUnit());
        change.put("previous_measured_at", record.getMeasuredAt());
        change.put("previous_notes", record.getNotes());
        change.put("previous_source", record.getSource());
        change.put("new_weight", input.getWeight());
        change.put("new_unit", normalizeUnit(input.getUnit()));
        change.put("new_measured_at", input.getMeasuredAt().trim());
        change.put("new_notes", blankToNull(input.getNotes()));
        change.put("new_source", blankToNull(input.getSource()));
        if (record.getChangeHistory() == null) record.setChangeHistory(new ArrayList<>());
        record.getChangeHistory().add(change);

        record.setWeight(input.getWeight());
        record.setUnit(normalizeUnit(input.getUnit()));
        record.setWeightKg(toKilograms(input.getWeight(), input.getUnit()));
        record.setMeasuredAt(input.getMeasuredAt().trim());
        record.setNotes(blankToNull(input.getNotes()));
        record.setSource(blankToNull(input.getSource()));
        record.setUpdatedByEmail(email);
        record.setUpdatedAt(new Date());
        weightRecordRepository.save(record);
        refreshAnimalWeight(animal);
        return Map.of("status", "success", "message", "Weight measurement updated", "record", toJson(record));
    }

    @DeleteMapping("/{recordId}")
    public Map<String, Object> delete(@PathVariable("livestockId") String livestockId,
                                      @PathVariable("recordId") String recordId,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);
        WeightRecord record = requireRecord(livestockId, recordId);

        Map<String, Object> change = new LinkedHashMap<>();
        change.put("action", "DELETED");
        change.put("changed_at", new Date());
        change.put("changed_by_email", email);
        change.put("weight", record.getWeight());
        change.put("unit", record.getUnit());
        change.put("measured_at", record.getMeasuredAt());
        if (record.getChangeHistory() == null) record.setChangeHistory(new ArrayList<>());
        record.getChangeHistory().add(change);
        record.setDeleted(true);
        record.setDeletedByEmail(email);
        record.setDeletedAt(new Date());
        record.setUpdatedByEmail(email);
        record.setUpdatedAt(new Date());
        weightRecordRepository.save(record);
        refreshAnimalWeight(animal);
        return Map.of("status", "success", "message", "Weight measurement removed");
    }

    private void validate(WeightRecord record) {
        if (record == null || record.getWeight() == null || !Double.isFinite(record.getWeight())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid weight is required");
        }
        String unit = normalizeUnit(record.getUnit());
        double kilograms = toKilograms(record.getWeight(), unit);
        if (kilograms < MIN_WEIGHT_KG || kilograms > MAX_WEIGHT_KG) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Weight must be greater than 0 and no more than 2,500 kg (or the equivalent in lb)");
        }
        if (record.getMeasuredAt() == null || record.getMeasuredAt().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A measurement date (YYYY-MM-DD) is required");
        }
        try {
            LocalDate measured = LocalDate.parse(record.getMeasuredAt().trim());
            if (measured.isAfter(LocalDate.now())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Measurement date cannot be in the future");
            }
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Measurement date must use YYYY-MM-DD");
        }
        if (record.getNotes() != null && record.getNotes().length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notes must be 2,000 characters or fewer");
        }
        if (record.getSource() != null && record.getSource().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Source must be 120 characters or fewer");
        }
        record.setUnit(unit);
    }

    private String normalizeUnit(String unit) {
        String normalized = unit == null || unit.isBlank() ? "KG" : unit.trim().toUpperCase(Locale.ROOT);
        if (!"KG".equals(normalized) && !"LB".equals(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unit must be kg or lb");
        }
        return normalized.toLowerCase();
    }

    private double toKilograms(Double weight, String unit) {
        return "lb".equalsIgnoreCase(normalizeUnit(unit)) ? weight * LB_TO_KG : weight;
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage weight records");
        }
    }

    private Livestock requireOwnedAnimal(String id, HttpSession session, String email) {
        Livestock animal = livestockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String role = auth.currentUserRole(session);
        String ownerEmail = animal.getCreatedByEmail() != null
                ? animal.getCreatedByEmail()
                : UserDisplayNameSupport.resolve(mongoTemplate, animal.getCreatedBy());
        if (!"ADMIN".equalsIgnoreCase(role) && (ownerEmail == null || !ownerEmail.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only manage weight records for your own animals");
        }
        return animal;
    }

    private WeightRecord requireRecord(String livestockId, String recordId) {
        WeightRecord record = weightRecordRepository.findByIdAndLivestockId(recordId, livestockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Weight measurement not found"));
        if (Boolean.TRUE.equals(record.getDeleted())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Weight measurement not found");
        }
        return record;
    }

    private void refreshAnimalWeight(Livestock animal) {
        List<WeightRecord> active = weightRecordRepository
                .findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(animal.getId());
        Double latestKg = active.stream()
                .filter(r -> r.getWeightKg() != null)
                .max(Comparator.comparing(WeightRecord::getMeasuredAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(WeightRecord::getWeightKg)
                .orElse(null);
        animal.setWeight(latestKg);
        animal.setUpdatedAt(new Date());
        livestockRepository.save(animal);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Map<String, Object> toJson(WeightRecord record) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", record.getId());
        json.put("livestock_id", record.getLivestockId());
        json.put("weight", record.getWeight());
        json.put("unit", record.getUnit());
        json.put("weight_kg", record.getWeightKg());
        json.put("measured_at", record.getMeasuredAt());
        json.put("notes", record.getNotes());
        json.put("source", record.getSource());
        json.put("created_by_email", record.getCreatedByEmail());
        json.put("created_at", record.getCreatedAt());
        json.put("updated_by_email", record.getUpdatedByEmail());
        json.put("updated_at", record.getUpdatedAt());
        json.put("change_history", record.getChangeHistory() == null ? List.of() : record.getChangeHistory());
        return json;
    }
}
