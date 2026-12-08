package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Permission-scoped herd analytics. Until multi-farm membership is introduced,
 * a farm filter represents the owner account that owns the animal records.
 */
@RestController
@RequestMapping("/api/livestock")
public class HerdAnalyticsController {
    private final LivestockRepository livestockRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final BreedingRecordRepository breedingRecordRepository;
    private final WeightRecordRepository weightRecordRepository;
    private final AuthSupport auth;

    public HerdAnalyticsController(LivestockRepository livestockRepository,
            HealthRecordRepository healthRecordRepository,
            BreedingRecordRepository breedingRecordRepository,
            WeightRecordRepository weightRecordRepository,
            AuthSupport auth) {
        this.livestockRepository = livestockRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.breedingRecordRepository = breedingRecordRepository;
        this.weightRecordRepository = weightRecordRepository;
        this.auth = auth;
    }

    @GetMapping("/analytics")
    public Map<String, Object> analytics(
            @RequestParam(name = "from", required = false) String fromValue,
            @RequestParam(name = "to", required = false) String toValue,
            @RequestParam(name = "farm_owner", required = false) String farmOwnerValue,
            HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access herd analytics");
        }

        LocalDate today = LocalDate.now();
        LocalDate from = parseOrDefault(fromValue, today.minusMonths(6), "from must use YYYY-MM-DD");
        LocalDate to = parseOrDefault(toValue, today, "to must use YYYY-MM-DD");
        if (from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be on or before to");
        }
        if (ChronoUnit.DAYS.between(from, to) > 3660) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date range cannot exceed ten years");
        }

        String farmOwner = farmOwnerValue == null || farmOwnerValue.isBlank()
                || "ALL".equalsIgnoreCase(farmOwnerValue.trim()) ? null : farmOwnerValue.trim();
        if (!"ADMIN".equalsIgnoreCase(role) && farmOwner != null && !farmOwner.equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only view analytics for your own farm");
        }

        List<Livestock> visibleAnimals = livestockRepository.findAll().stream()
                .filter(animal -> {
                    String owner = ownerEmail(animal);
                    if ("ADMIN".equalsIgnoreCase(role)) {
                        return farmOwner == null || (owner != null && owner.equalsIgnoreCase(farmOwner));
                    }
                    return owner != null && owner.equalsIgnoreCase(email);
                }).toList();
        Set<String> animalIds = visibleAnimals.stream().map(Livestock::getId).collect(Collectors.toSet());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("filters", Map.of("from", from.toString(), "to", to.toString(),
                "farm_owner", farmOwner == null ? "ALL" : farmOwner));
        response.put("farm_options", farmOptions(livestockRepository.findAll(), role, email));
        response.put("herd", herdSummary(visibleAnimals, from, to));
        response.put("health", healthSummary(animalIds, from, to, today));
        response.put("breeding", breedingSummary(animalIds, from, to, today));
        response.put("growth", growthSummary(animalIds, from, to));
        response.put("generated_at", Instant.now().toString());
        return response;
    }

    private Map<String, Object> herdSummary(List<Livestock> animals, LocalDate from, LocalDate to) {
        Map<String, Object> herd = new LinkedHashMap<>();
        herd.put("total", animals.size());
        herd.put("by_species", countBy(animals, a -> a.getSpecies()));
        herd.put("by_status", countBy(animals, a -> normalize(a.getStatus(), "ACTIVE")));
        herd.put("by_sex", countBy(animals, a -> normalize(a.getGender(), "Unknown")));
        List<Map<String, Object>> changes = animals.stream()
                .map(animal -> {
                    Date changed = animal.getUpdatedAt() != null ? animal.getUpdatedAt() : animal.getCreatedAt();
                    LocalDate changedDate = dateOf(changed);
                    if (changedDate == null || changedDate.isBefore(from) || changedDate.isAfter(to)) return null;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("livestock_id", animal.getId());
                    item.put("id_tag", animal.getIdTag());
                    item.put("species", animal.getSpecies());
                    item.put("breed", animal.getBreed());
                    item.put("owner_email", ownerEmail(animal));
                    item.put("changed_at", changed.toInstant().toString());
                    item.put("change_type", animal.getCreatedAt() != null && changed.equals(animal.getCreatedAt())
                            ? "REGISTERED" : "UPDATED");
                    return item;
                })
                .filter(item -> item != null)
                .sorted((a, b) -> ((String) b.get("changed_at")).compareTo((String) a.get("changed_at")))
                .limit(20).toList();
        herd.put("recent_changes", changes);
        herd.put("recent_changes_count", changes.size());
        return herd;
    }

    private Map<String, Object> healthSummary(Set<String> animalIds, LocalDate from, LocalDate to, LocalDate today) {
        List<Map<String, Object>> due = new ArrayList<>();
        for (HealthRecord record : healthRecordRepository.findAll()) {
            if (!animalIds.contains(record.getLivestockId())) continue;
            String type = normalize(record.getType(), "");
            if (!List.of("VACCINATION", "TREATMENT", "DEWORMING").contains(type.toUpperCase())) continue;
            LocalDate dueDate = parseOptional(record.getNextDueDate());
            if (dueDate == null || dueDate.isBefore(from) || dueDate.isAfter(to)) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("livestock_id", record.getLivestockId());
            item.put("record_id", record.getId());
            item.put("record_type", record.getType());
            item.put("record_date", record.getRecordDate());
            item.put("next_due_date", dueDate.toString());
            item.put("overdue", dueDate.isBefore(today));
            item.put("days_until_due", ChronoUnit.DAYS.between(today, dueDate));
            due.add(item);
        }
        due.sort(Comparator.comparing(item -> (String) item.get("next_due_date")));
        long overdue = due.stream().filter(item -> Boolean.TRUE.equals(item.get("overdue"))).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("upcoming_count", due.size() - overdue);
        result.put("overdue_count", overdue);
        result.put("tasks", due);
        return result;
    }

    private Map<String, Object> breedingSummary(Set<String> animalIds, LocalDate from, LocalDate to, LocalDate today) {
        Map<String, List<BreedingRecord>> byAnimal = breedingRecordRepository.findAll().stream()
                .filter(record -> animalIds.contains(record.getLivestockId()))
                .collect(Collectors.groupingBy(BreedingRecord::getLivestockId));
        List<Map<String, Object>> pregnancies = new ArrayList<>();
        List<Map<String, Object>> births = new ArrayList<>();
        for (Map.Entry<String, List<BreedingRecord>> entry : byAnimal.entrySet()) {
            List<BreedingRecord> events = entry.getValue();
            BreedingRecord latestConfirmation = events.stream()
                    .filter(event -> BreedingRecord.PREGNANCY_CONFIRMATION.equals(event.getEventType()))
                    .max(Comparator.comparing(BreedingRecord::getEventDate,
                            Comparator.nullsLast(Comparator.naturalOrder())))
                    .orElse(null);
            if (latestConfirmation == null) continue;
            LocalDate confirmedDate = parseOptional(latestConfirmation.getEventDate());
            if (confirmedDate == null) continue;
            boolean ended = events.stream().anyMatch(event -> {
                LocalDate eventDate = parseOptional(event.getEventDate());
                if (eventDate == null || eventDate.isBefore(confirmedDate)) return false;
                if (BreedingRecord.MATING.equals(event.getEventType())) return eventDate.isAfter(confirmedDate);
                if (BreedingRecord.BIRTH.equals(event.getEventType())) return true;
                return BreedingRecord.PREGNANCY_OUTCOME.equals(event.getEventType())
                        && !"PREGNANT".equalsIgnoreCase(event.getOutcome());
            });
            if (ended) continue;

            Map<String, Object> pregnancy = new LinkedHashMap<>();
            pregnancy.put("livestock_id", entry.getKey());
            pregnancy.put("confirmation_date", confirmedDate.toString());
            pregnancy.put("expected_birth_date", latestConfirmation.getExpectedBirthDate());
            pregnancy.put("sire_id", latestConfirmation.getSireId());
            if (!confirmedDate.isBefore(from) && !confirmedDate.isAfter(to)) {
                pregnancies.add(pregnancy);
            }

            LocalDate expected = parseOptional(latestConfirmation.getExpectedBirthDate());
            if (expected != null && !expected.isBefore(from) && !expected.isAfter(to)) {
                Map<String, Object> birth = new LinkedHashMap<>(pregnancy);
                birth.put("days_until_due", ChronoUnit.DAYS.between(today, expected));
                birth.put("overdue", expected.isBefore(today));
                births.add(birth);
            }
        }
        births.sort(Comparator.comparing(item -> (String) item.get("expected_birth_date"),
                Comparator.nullsLast(Comparator.naturalOrder())));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("confirmed_pregnancies", pregnancies.size());
        result.put("pregnancies", pregnancies);
        result.put("expected_births", births);
        return result;
    }

    private Map<String, Object> growthSummary(Set<String> animalIds, LocalDate from, LocalDate to) {
        Map<YearMonth, List<Double>> monthly = new java.util.TreeMap<>();
        for (String animalId : animalIds) {
            for (WeightRecord record : weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(animalId)) {
                LocalDate measured = parseOptional(record.getMeasuredAt());
                if (measured == null || measured.isBefore(from) || measured.isAfter(to) || record.getWeightKg() == null) continue;
                monthly.computeIfAbsent(YearMonth.from(measured), ignored -> new ArrayList<>()).add(record.getWeightKg());
            }
        }
        List<Map<String, Object>> trend = monthly.entrySet().stream().map(entry -> {
            List<Double> values = entry.getValue();
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("month", entry.getKey().toString());
            point.put("measurements", values.size());
            point.put("average_weight_kg", round(values.stream().mapToDouble(Double::doubleValue).average().orElse(0)));
            point.put("min_weight_kg", round(values.stream().mapToDouble(Double::doubleValue).min().orElse(0)));
            point.put("max_weight_kg", round(values.stream().mapToDouble(Double::doubleValue).max().orElse(0)));
            return point;
        }).toList();
        long count = trend.stream().mapToLong(point -> ((Number) point.get("measurements")).longValue()).sum();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("measurement_count", count);
        result.put("trend", trend);
        result.put("source", "recorded_weight_measurements");
        return result;
    }

    private List<Map<String, Object>> farmOptions(List<Livestock> all, String role, String email) {
        Map<String, Map<String, Object>> options = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Livestock animal : all) {
            String owner = ownerEmail(animal);
            if (owner == null) continue;
            if (!"ADMIN".equalsIgnoreCase(role) && !owner.equalsIgnoreCase(email)) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("email", owner);
            item.put("name", owner);
            options.putIfAbsent(owner, item);
        }
        if (!"ADMIN".equalsIgnoreCase(role) && !options.containsKey(email)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("email", email);
            item.put("name", email);
            options.put(email, item);
        }
        return new ArrayList<>(options.values());
    }

    private Map<String, Long> countBy(List<Livestock> animals, java.util.function.Function<Livestock, String> key) {
        return animals.stream().collect(Collectors.groupingBy(animal -> normalize(key.apply(animal), "Unknown"),
                java.util.TreeMap::new, Collectors.counting()));
    }

    private LocalDate parseOrDefault(String value, LocalDate fallback, String message) {
        if (value == null || value.isBlank()) return fallback;
        try { return LocalDate.parse(value.trim()); }
        catch (DateTimeParseException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    }

    private LocalDate parseOptional(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value.trim()); }
        catch (DateTimeParseException ex) { return null; }
    }

    private LocalDate dateOf(Date value) {
        return value == null ? null : value.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private String ownerEmail(Livestock animal) {
        return animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
    }

    private String normalize(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().toUpperCase();
    }

    private double round(double value) { return Math.round(value * 100.0d) / 100.0d; }
}
