package com.livestock;

import jakarta.servlet.http.HttpSession;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class MedicationTreatmentController {
    private final MedicationProductRepository products;
    private final MedicationTreatmentRepository treatments;
    private final HealthRecordRepository healthRecords;
    private final HealthRecordAuditRepository audits;
    private final LivestockRepository livestock;
    private final AuthSupport auth;

    public MedicationTreatmentController(MedicationProductRepository products,
            MedicationTreatmentRepository treatments, HealthRecordRepository healthRecords,
            HealthRecordAuditRepository audits, LivestockRepository livestock, AuthSupport auth) {
        this.products = products;
        this.treatments = treatments;
        this.healthRecords = healthRecords;
        this.audits = audits;
        this.livestock = livestock;
        this.auth = auth;
    }

    public record TreatmentRequest(String livestock_id, String record_date, BigDecimal quantity_used,
            String vet, String notes, Integer meat_withdrawal_days, Integer milk_withdrawal_days) {}

    @PostMapping("/api/medications/{productId}/treatments")
    @Transactional
    public Map<String, Object> recordTreatment(@PathVariable String productId,
            @RequestBody TreatmentRequest request, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        if (request == null || request.livestock_id() == null || request.livestock_id().isBlank()) {
            throw badRequest("An animal is required");
        }
        LocalDate treatmentDate = parseDate(request.record_date(), "Treatment date must use YYYY-MM-DD");
        BigDecimal quantity = request.quantity_used();
        if (quantity == null || quantity.signum() <= 0) throw badRequest("Quantity used must be greater than zero");
        if (quantity.stripTrailingZeros().scale() > 3) {
            throw badRequest("Quantity used supports at most three decimal places");
        }
        int meatDays = nonNegative(request.meat_withdrawal_days());
        int milkDays = nonNegative(request.milk_withdrawal_days());

        MedicationProduct product = products.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication product not found"));
        if (!"ADMIN".equalsIgnoreCase(role) && !product.getOwnerEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication product not found");
        }
        Livestock animal = livestock.findById(request.livestock_id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String animalOwner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role) && (animalOwner == null || !animalOwner.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only record treatments for your own animals");
        }
        if (product.getExpiryDate() != null && !product.getExpiryDate().isBlank()
                && LocalDate.parse(product.getExpiryDate()).isBefore(treatmentDate)) {
            throw badRequest("Expired medication cannot be recorded as a treatment");
        }
        if (product.getQuantity().compareTo(quantity) < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient medication stock");
        }

        HealthRecord record = new HealthRecord();
        record.setLivestockId(animal.getId());
        record.setType(HealthRecord.TYPE_TREATMENT);
        record.setRecordDate(treatmentDate.toString());
        record.setVet(blankToNull(request.vet()));
        record.setNotes(blankToNull(request.notes()));
        record.setCreatedByEmail(email);
        record.setCreatedAt(new java.util.Date());
        record = healthRecords.save(record);

        HealthRecordAudit audit = new HealthRecordAudit();
        audit.setRecordId(record.getId());
        audit.setLivestockId(animal.getId());
        audit.setAction("CREATED");
        audit.setChangedByEmail(email);
        audit.setChangedAt(new java.util.Date());
        audit.setType(record.getType());
        audit.setRecordDate(record.getRecordDate());
        audit.setProvider(record.getVet());
        audit.setNotes(record.getNotes());
        audits.save(audit);

        MedicationTreatment treatment = new MedicationTreatment();
        treatment.setHealthRecordId(record.getId());
        treatment.setProductId(product.getId());
        treatment.setLivestockId(animal.getId());
        treatment.setOwnerEmail(animalOwner == null ? email : animalOwner);
        treatment.setQuantityUsed(quantity);
        treatment.setMeatWithdrawalDays(meatDays);
        treatment.setMilkWithdrawalDays(milkDays);
        treatment.setMeatReleaseDate(treatmentDate.plusDays(meatDays).toString());
        treatment.setMilkReleaseDate(treatmentDate.plusDays(milkDays).toString());
        treatments.save(treatment);

        product.setQuantity(product.getQuantity().subtract(quantity));
        products.save(product);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "success");
        result.put("health_record_id", record.getId());
        result.put("product_id", product.getId());
        result.put("remaining_quantity", product.getQuantity());
        result.put("unit", product.getUnit());
        result.put("meat_release_date", treatment.getMeatReleaseDate());
        result.put("milk_release_date", treatment.getMilkReleaseDate());
        result.put("meat_withdrawal_days", meatDays);
        result.put("milk_withdrawal_days", milkDays);
        result.put("message", "Treatment recorded and medication stock adjusted. Follow veterinary and product-label guidance.");
        return result;
    }

    @GetMapping("/api/medications/withdrawals")
    public List<Map<String, Object>> withdrawalWarnings(HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        List<MedicationTreatment> records;
        if ("ADMIN".equalsIgnoreCase(role)) {
            records = treatments.findAll();
        } else {
            records = livestock.findAll().stream()
                    .filter(animal -> {
                        String currentOwner = animal.getCreatedByEmail() != null
                                ? animal.getCreatedByEmail() : animal.getCreatedBy();
                        return currentOwner != null && currentOwner.equalsIgnoreCase(email);
                    })
                    .flatMap(animal -> treatments.findByLivestockId(animal.getId()).stream())
                    .toList();
        }
        LocalDate today = LocalDate.now();
        return records.stream().filter(t -> LocalDate.parse(t.getMeatReleaseDate()).isAfter(today)
                        || LocalDate.parse(t.getMilkReleaseDate()).isAfter(today))
                .map(t -> withdrawalJson(t, today)).toList();
    }

    @GetMapping("/api/livestock/{livestockId}/withdrawal-status")
    public Map<String, Object> animalWithdrawalStatus(@PathVariable String livestockId, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        Livestock animal = livestock.findById(livestockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String owner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role) && (owner == null || !owner.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found");
        }
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> active = treatments.findByLivestockId(livestockId).stream()
                .filter(t -> LocalDate.parse(t.getMeatReleaseDate()).isAfter(today)
                        || LocalDate.parse(t.getMilkReleaseDate()).isAfter(today))
                .map(t -> withdrawalJson(t, today)).toList();
        return Map.of("livestock_id", livestockId, "on_withdrawal", !active.isEmpty(), "warnings", active);
    }

    private Map<String, Object> withdrawalJson(MedicationTreatment t, LocalDate today) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("health_record_id", t.getHealthRecordId());
        result.put("livestock_id", t.getLivestockId());
        result.put("product_id", t.getProductId());
        result.put("meat_release_date", t.getMeatReleaseDate());
        result.put("milk_release_date", t.getMilkReleaseDate());
        result.put("meat_withdrawal_active", LocalDate.parse(t.getMeatReleaseDate()).isAfter(today));
        result.put("milk_withdrawal_active", LocalDate.parse(t.getMilkReleaseDate()).isAfter(today));
        return result;
    }

    private void requireStaff(String role) {
        if ("BUYER".equalsIgnoreCase(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Buyers cannot manage medication treatments");
    }
    private int nonNegative(Integer days) {
        if (days == null || days < 0 || days > 3650) throw badRequest("Withdrawal days must be between 0 and 3650");
        return days;
    }
    private LocalDate parseDate(String value, String message) {
        try { return LocalDate.parse(value); }
        catch (RuntimeException e) { throw badRequest(message); }
    }
    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
