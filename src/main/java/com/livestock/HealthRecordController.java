package com.livestock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpSession;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * Per-animal health records (vaccinations, treatments, checkups). Records
 * belong to a livestock record and can only be managed by the animal's owner
 * or an admin. Vaccination records with a next_due_date produce due/overdue
 * reminders on the dashboard and in-app notifications.
 */
@RestController
@Transactional
@RequestMapping("/api/livestock/{livestockId}/health-records")
public class HealthRecordController {

    // Reminders start this many days before the next due date
    private static final int REMINDER_WINDOW_DAYS = 30;

    private final HealthRecordRepository healthRecordRepository;
    private final HealthRecordAuditRepository auditRepository;
    private final LivestockRepository livestockRepository;
    private final MedicationStockRepository medicationStockRepository;
    private final InventoryMovementSupport inventoryMovements;
    private final AuthSupport auth;
    private final NotificationSupport notifications;

    public HealthRecordController(HealthRecordRepository healthRecordRepository,
                                  HealthRecordAuditRepository auditRepository,
                                  LivestockRepository livestockRepository,
                                  MedicationStockRepository medicationStockRepository,
                                  InventoryMovementSupport inventoryMovements,
                                  AuthSupport auth,
                                  NotificationSupport notifications) {
        this.healthRecordRepository = healthRecordRepository;
        this.auditRepository = auditRepository;
        this.livestockRepository = livestockRepository;
        this.medicationStockRepository = medicationStockRepository;
        this.inventoryMovements = inventoryMovements;
        this.auth = auth;
        this.notifications = notifications;
    }

    @GetMapping({"", "/"})
    public List<Map<String, Object>> list(@PathVariable("livestockId") String livestockId, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        requireOwnedAnimal(livestockId, session, email);
        return healthRecordRepository.findByLivestockId(livestockId).stream()
                .sorted(Comparator.comparing(HealthRecord::getRecordDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toJson)
                .collect(Collectors.toList());
    }

    @PostMapping({"", "/"})
    public Map<String, Object> create(@PathVariable("livestockId") String livestockId,
                                      @RequestBody HealthRecord record,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);

        validate(record);

        record.setId(null);
        record.setLivestockId(animal.getId());
        record.setCreatedByEmail(email);
        record.setCreatedAt(new Date());
        applyMedicationStock(record, email, session);
        healthRecordRepository.save(record);
        audit(record, "CREATED", email);

        // A vaccination records the animal as vaccinated right away
        if (isVaccination(record.getType())) {
            animal.setVaccinationStatus("Vaccinated");
            animal.setUpdatedAt(new Date());
            livestockRepository.save(animal);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "success");
        body.put("message", "Health record saved");
        body.put("record", toJson(record));
        return body;
    }

    @DeleteMapping("/{recordId}")
    public Map<String, Object> delete(@PathVariable("livestockId") String livestockId,
                                      @PathVariable("recordId") String recordId,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);

        HealthRecord record = healthRecordRepository.findById(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Health record not found"));
        if (!livestockId.equals(record.getLivestockId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Health record not found for this animal");
        }
        boolean wasVaccination = isVaccination(record.getType());
        audit(record, "DELETED", email);
        restoreMedicationStock(record, email, session);
        healthRecordRepository.delete(record);
        if (wasVaccination) {
            refreshVaccinationStatus(animal);
        }
        return Map.of("status", "success", "message", "Health record deleted");
    }

    @PutMapping("/{recordId}")
    public Map<String, Object> update(@PathVariable("livestockId") String livestockId,
                                      @PathVariable("recordId") String recordId,
                                      @RequestBody HealthRecord input,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(livestockId, session, email);
        HealthRecord existing = healthRecordRepository.findById(recordId)
                .filter(record -> livestockId.equals(record.getLivestockId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Health record not found"));
        validate(input);
        validateMedicationStockInput(input, existing, email, session);
        boolean vaccinationChanged = isVaccination(existing.getType()) || isVaccination(input.getType());
        audit(existing, "UPDATED_BEFORE", email);
        restoreMedicationStock(existing, email, session);
        applyMedicationStock(input, email, session);
        existing.setType(input.getType());
        existing.setRecordDate(input.getRecordDate());
        existing.setVet(input.getVet());
        existing.setNotes(input.getNotes());
        existing.setNextDueDate(input.getNextDueDate());
        existing.setMedicationId(input.getMedicationId());
        existing.setMedicationName(input.getMedicationName());
        existing.setMedicationBatch(input.getMedicationBatch());
        existing.setQuantityUsed(input.getQuantityUsed());
        existing.setQuantityUnit(input.getQuantityUnit());
        existing.setMeatWithdrawalDays(input.getMeatWithdrawalDays());
        existing.setMilkWithdrawalDays(input.getMilkWithdrawalDays());
        existing.setMeatReleaseDate(input.getMeatReleaseDate());
        existing.setMilkReleaseDate(input.getMilkReleaseDate());
        healthRecordRepository.save(existing);
        audit(existing, "UPDATED_AFTER", email);
        if (vaccinationChanged) {
            refreshVaccinationStatus(animal);
        }
        return Map.of("status", "success", "message", "Health record updated", "record", toJson(existing));
    }

    @GetMapping("/{recordId}/history")
    public List<Map<String, Object>> history(@PathVariable("livestockId") String livestockId,
                                              @PathVariable("recordId") String recordId,
                                              HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        requireOwnedAnimal(livestockId, session, email);
        List<HealthRecordAudit> entries = auditRepository.findByRecordIdOrderByChangedAtDesc(recordId).stream()
                .filter(entry -> livestockId.equals(entry.getLivestockId())).toList();
        if (entries.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Health record history not found");
        }
        return entries.stream().map(entry -> {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("id", entry.getId());
            json.put("action", entry.getAction());
            json.put("changed_by_email", entry.getChangedByEmail());
            json.put("changed_at", entry.getChangedAt());
            json.put("type", entry.getType());
            json.put("record_date", entry.getRecordDate());
            json.put("vet", entry.getProvider());
            json.put("notes", entry.getNotes());
            json.put("next_due_date", entry.getNextDueDate());
            json.put("medication_id", entry.getMedicationId());
            json.put("medication_name", entry.getMedicationName());
            json.put("medication_batch", entry.getMedicationBatch());
            json.put("quantity_used", entry.getQuantityUsed());
            json.put("quantity_unit", entry.getQuantityUnit());
            json.put("meat_withdrawal_days", entry.getMeatWithdrawalDays());
            json.put("milk_withdrawal_days", entry.getMilkWithdrawalDays());
            json.put("meat_release_date", entry.getMeatReleaseDate());
            json.put("milk_release_date", entry.getMilkReleaseDate());
            return json;
        }).toList();
    }

    private void audit(HealthRecord record, String action, String email) {
        HealthRecordAudit entry = new HealthRecordAudit();
        entry.setRecordId(record.getId());
        entry.setLivestockId(record.getLivestockId());
        entry.setAction(action);
        entry.setChangedByEmail(email);
        entry.setChangedAt(new Date());
        entry.setType(record.getType());
        entry.setRecordDate(record.getRecordDate());
        entry.setProvider(record.getVet());
        entry.setNotes(record.getNotes());
        entry.setNextDueDate(record.getNextDueDate());
        entry.setMedicationId(record.getMedicationId());
        entry.setMedicationName(record.getMedicationName());
        entry.setMedicationBatch(record.getMedicationBatch());
        entry.setQuantityUsed(record.getQuantityUsed());
        entry.setQuantityUnit(record.getQuantityUnit());
        entry.setMeatWithdrawalDays(record.getMeatWithdrawalDays());
        entry.setMilkWithdrawalDays(record.getMilkWithdrawalDays());
        entry.setMeatReleaseDate(record.getMeatReleaseDate());
        entry.setMilkReleaseDate(record.getMilkReleaseDate());
        auditRepository.save(entry);
    }

    private void validate(HealthRecord record) {
        if (record == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A health record is required");
        }
        String type = record.getType() == null ? "" : record.getType().trim();
        if (!List.of(HealthRecord.TYPE_VACCINATION, HealthRecord.TYPE_DEWORMING,
                HealthRecord.TYPE_TREATMENT, HealthRecord.TYPE_DIAGNOSIS,
                HealthRecord.TYPE_VET_VISIT, HealthRecord.TYPE_CHECKUP).stream()
                .anyMatch(allowed -> allowed.equalsIgnoreCase(type))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Type must be Vaccination, Deworming, Treatment, Diagnosis, Vet Visit or Checkup");
        }
        record.setType(capitalize(type));
        if (!isValidDate(record.getRecordDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A valid record date (YYYY-MM-DD) is required");
        }
        if (record.getNextDueDate() != null && !record.getNextDueDate().isBlank()
                && !isValidDate(record.getNextDueDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Next due date must be a valid date (YYYY-MM-DD)");
        }
        if ((record.getMeatWithdrawalDays() != null && record.getMeatWithdrawalDays() < 0)
                || (record.getMilkWithdrawalDays() != null && record.getMilkWithdrawalDays() < 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Withdrawal days cannot be negative");
        }
    }

    private void validateMedicationStockInput(HealthRecord input, HealthRecord existing,
                                              String email, HttpSession session) {
        if (input.getMedicationId() == null || input.getMedicationId().isBlank()) return;
        if (!HealthRecord.TYPE_TREATMENT.equalsIgnoreCase(input.getType())
                && !HealthRecord.TYPE_DEWORMING.equalsIgnoreCase(input.getType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Medication stock can only be used on treatment or deworming records");
        }
        double used = input.getQuantityUsed() == null ? 0 : input.getQuantityUsed();
        if (!Double.isFinite(used) || used <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity used must be greater than zero");
        }
        MedicationStock stock = medicationStockRepository.findById(input.getMedicationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication stock item not found"));
        requireMedicationOwner(stock, email, session);
        if (!stock.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived medication cannot be used");
        if (stock.getExpiryDate() != null && LocalDate.parse(stock.getExpiryDate()).isBefore(LocalDate.parse(input.getRecordDate()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Expired medication cannot be used for a treatment");
        }
        double available = inventoryMovements.medicationBalance(stock).doubleValue();
        if (existing != null && input.getMedicationId().equals(existing.getMedicationId())
                && existing.getQuantityUsed() != null) {
            available += existing.getQuantityUsed();
        }
        if (available < used) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Insufficient medication stock. Available: " + available + " " + stock.getUnit());
        }
    }

    private void applyMedicationStock(HealthRecord record, String email, HttpSession session) {
        String medicationId = record.getMedicationId();
        if (medicationId != null && !medicationId.isBlank()) {
            if (!HealthRecord.TYPE_TREATMENT.equalsIgnoreCase(record.getType())
                    && !HealthRecord.TYPE_DEWORMING.equalsIgnoreCase(record.getType())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Medication stock can only be used on treatment or deworming records");
            }
            MedicationStock stock = medicationStockRepository.findById(medicationId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication stock item not found"));
            requireMedicationOwner(stock, email, session);
            if (!stock.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived medication cannot be used");
            double used = record.getQuantityUsed() == null ? 0 : record.getQuantityUsed();
            if (!Double.isFinite(used) || used <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity used must be greater than zero");
            }
            if (stock.getExpiryDate() != null && LocalDate.parse(stock.getExpiryDate()).isBefore(LocalDate.parse(record.getRecordDate()))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Expired medication cannot be used for a treatment");
            }
            BigDecimal currentStock = inventoryMovements.medicationBalance(stock);
            if (currentStock.compareTo(BigDecimal.valueOf(used)) < 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Insufficient medication stock. Available: " + currentStock + " " + stock.getUnit());
            }
            BigDecimal balance = inventoryMovements.recordMedicationMovement(stock, "USAGE",
                    BigDecimal.valueOf(used), record.getRecordDate(), stock.getSupplier(),
                    "Health record treatment", "Medication consumed for " + record.getType(),
                    null, record.getLivestockId());
            stock.setQuantity(balance.doubleValue());
            stock.setUpdatedAt(new Date());
            medicationStockRepository.save(stock);
            record.setMedicationName(stock.getProductName());
            record.setMedicationBatch(stock.getBatchNumber());
            record.setQuantityUnit(stock.getUnit());
        }
        int meatDays = record.getMeatWithdrawalDays() == null ? 0 : record.getMeatWithdrawalDays();
        int milkDays = record.getMilkWithdrawalDays() == null ? 0 : record.getMilkWithdrawalDays();
        record.setMeatWithdrawalDays(meatDays);
        record.setMilkWithdrawalDays(milkDays);
        record.setMeatReleaseDate(meatDays > 0
                ? LocalDate.parse(record.getRecordDate()).plusDays(meatDays).toString() : null);
        record.setMilkReleaseDate(milkDays > 0
                ? LocalDate.parse(record.getRecordDate()).plusDays(milkDays).toString() : null);
    }

    private void restoreMedicationStock(HealthRecord record, String email, HttpSession session) {
        if (record.getMedicationId() == null || record.getMedicationId().isBlank()
                || record.getQuantityUsed() == null || record.getQuantityUsed() <= 0) return;
        MedicationStock stock = medicationStockRepository.findById(record.getMedicationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Linked medication stock is missing; cannot safely restore inventory"));
        requireMedicationOwner(stock, email, session);
        BigDecimal balance = inventoryMovements.recordMedicationMovement(stock, "ADJUSTMENT",
                BigDecimal.valueOf(record.getQuantityUsed()), record.getRecordDate(), stock.getSupplier(),
                "Health record reversal", "Restored stock when treatment record was edited or deleted",
                null, record.getLivestockId());
        stock.setQuantity(balance.doubleValue());
        stock.setUpdatedAt(new Date());
        medicationStockRepository.save(stock);
    }

    private void requireMedicationOwner(MedicationStock stock, String email, HttpSession session) {
        if (!"ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && (stock.getOwnerEmail() == null || !stock.getOwnerEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only use your own medication stock");
        }
    }

    public static boolean isWithdrawalActive(String releaseDate) {
        if (releaseDate == null || releaseDate.isBlank()) return false;
        try {
            return !LocalDate.now().isAfter(LocalDate.parse(releaseDate));
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    private boolean isVaccination(String type) {
        return type != null && HealthRecord.TYPE_VACCINATION.equalsIgnoreCase(type.trim());
    }

    private void refreshVaccinationStatus(Livestock animal) {
        boolean hasVaccination = healthRecordRepository.findByLivestockId(animal.getId()).stream()
                .anyMatch(record -> isVaccination(record.getType()));
        animal.setVaccinationStatus(hasVaccination ? "Vaccinated" : "Not Vaccinated");
        animal.setUpdatedAt(new Date());
        livestockRepository.save(animal);
    }

    private String capitalize(String value) {
        String trimmed = value.trim().toLowerCase();
        return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1);
    }

    private boolean isValidDate(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            LocalDate.parse(value.trim());
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage health records");
        }
    }

    private Livestock requireAnimal(String id) {
        return livestockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
    }

    private Livestock requireOwnedAnimal(String id, HttpSession session, String email) {
        Livestock animal = requireAnimal(id);
        String role = auth.currentUserRole(session);
        String ownerEmail = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role)
                && (ownerEmail == null || !ownerEmail.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage health records for your own animals");
        }
        return animal;
    }

    private Map<String, Object> toJson(HealthRecord r) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", r.getId());
        json.put("livestock_id", r.getLivestockId());
        json.put("type", r.getType());
        json.put("record_date", r.getRecordDate());
        json.put("vet", r.getVet());
        json.put("notes", r.getNotes());
        json.put("next_due_date", r.getNextDueDate());
        json.put("medication_id", r.getMedicationId());
        json.put("medication_name", r.getMedicationName());
        json.put("medication_batch", r.getMedicationBatch());
        json.put("quantity_used", r.getQuantityUsed());
        json.put("quantity_unit", r.getQuantityUnit());
        json.put("meat_withdrawal_days", r.getMeatWithdrawalDays());
        json.put("milk_withdrawal_days", r.getMilkWithdrawalDays());
        json.put("meat_release_date", r.getMeatReleaseDate());
        json.put("milk_release_date", r.getMilkReleaseDate());
        json.put("meat_withdrawal_active", isWithdrawalActive(r.getMeatReleaseDate()));
        json.put("milk_withdrawal_active", isWithdrawalActive(r.getMilkReleaseDate()));
        json.put("created_by_email", r.getCreatedByEmail());
        json.put("created_at", r.getCreatedAt());
        return json;
    }

    /** Days until the record's next due date; null when no due date is set. */
    public static Integer daysUntilDue(HealthRecord record) {
        if (record.getNextDueDate() == null || record.getNextDueDate().isBlank()) {
            return null;
        }
        try {
            LocalDate due = LocalDate.parse(record.getNextDueDate().trim());
            return (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), due);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Whether a record counts for due/overdue vaccination reminders. */
    public static boolean isReminderCandidate(HealthRecord record) {
        Integer days = daysUntilDue(record);
        return days != null && days <= REMINDER_WINDOW_DAYS;
    }
}
