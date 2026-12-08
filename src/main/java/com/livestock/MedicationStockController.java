package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/medications")
public class MedicationStockController {
    private final MedicationStockRepository stockRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryMovementSupport movementSupport;
    private final LivestockRepository livestockRepository;
    private final AuthSupport auth;

    public MedicationStockController(MedicationStockRepository stockRepository,
            HealthRecordRepository healthRecordRepository, InventoryMovementRepository movementRepository,
            InventoryMovementSupport movementSupport, LivestockRepository livestockRepository, AuthSupport auth) {
        this.stockRepository = stockRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.movementRepository = movementRepository;
        this.movementSupport = movementSupport;
        this.livestockRepository = livestockRepository;
        this.auth = auth;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        List<MedicationStock> stocks = "ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                ? stockRepository.findByActiveTrue() : stockRepository.findByOwnerEmailIgnoreCaseAndActiveTrue(email);
        return stocks.stream().sorted((a, b) -> a.getProductName().compareToIgnoreCase(b.getProductName()))
                .map(item -> toJson(item, movementSupport.medicationBalance(item).doubleValue())).toList();
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestBody MedicationStock input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        validate(input);
        double openingQuantity = input.getQuantity();
        input.setId(null);
        input.setOwnerEmail(email);
        input.setActive(true);
        input.setQuantity(0);
        input.setCreatedAt(new Date());
        input.setUpdatedAt(new Date());
        MedicationStock saved = stockRepository.save(input);
        BigDecimal balance = BigDecimal.ZERO.setScale(3);
        if (openingQuantity > 0) {
            balance = movementSupport.recordMedicationMovement(saved, "OPENING",
                    BigDecimal.valueOf(openingQuantity), LocalDate.now().toString(),
                    saved.getSupplier(), "Opening balance", "Initial medication stock", null, null);
        }
        saved.setQuantity(balance.doubleValue());
        saved.setUpdatedAt(new Date());
        saved = stockRepository.save(saved);
        return Map.of("status", "success", "medication",
                toJson(saved, balance.doubleValue()));
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable String id, @RequestBody MedicationStock input,
            HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock existing = requireOwned(id, email, session);
        if (!existing.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived medication stock cannot be edited");
        validate(input);
        BigDecimal current = movementSupport.medicationBalance(existing);
        BigDecimal requested = BigDecimal.valueOf(input.getQuantity()).setScale(3, java.math.RoundingMode.HALF_UP);
        BigDecimal delta = requested.subtract(current);
        BigDecimal balance = current;
        if (delta.signum() != 0) {
            balance = movementSupport.recordMedicationMovement(existing, "ADJUSTMENT", delta,
                    LocalDate.now().toString(), blankToNull(input.getSupplier()),
                    "Medication stock edit", "Quantity changed through the medication editor", null, null);
        }
        existing.setProductName(input.getProductName().trim());
        existing.setBatchNumber(input.getBatchNumber().trim());
        existing.setQuantity(balance.doubleValue());
        existing.setUnit(input.getUnit().trim());
        existing.setExpiryDate(input.getExpiryDate());
        existing.setSupplier(blankToNull(input.getSupplier()));
        existing.setLowStockThreshold(input.getLowStockThreshold());
        existing.setUpdatedAt(new Date());
        MedicationStock saved = stockRepository.save(existing);
        return Map.of("status", "success", "medication", toJson(saved, balance.doubleValue()));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, Object> delete(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock existing = requireOwned(id, email, session);
        if (healthRecordRepository.countByMedicationId(id) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This product is linked to treatment history. Archive it instead of deleting it.");
        }
        existing.setActive(false);
        existing.setUpdatedAt(new Date());
        stockRepository.save(existing);
        return Map.of("status", "success", "message", "Medication stock archived");
    }

    @GetMapping("/{id}/movements")
    public List<Map<String, Object>> movements(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock item = requireOwned(id, email, session);
        return movementRepository.findByMedicationStockIdOrderByMovementDateDescCreatedAtDesc(id)
                .stream().map(this::movementJson).toList();
    }

    @PostMapping("/{id}/movements")
    @Transactional
    public Map<String, Object> addMovement(@PathVariable String id,
            @RequestBody MovementInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock item = requireOwned(id, email, session);
        if (!item.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived medication stock cannot receive movements");
        validateMovement(input);
        validateAnimalOwner(input.livestock_id(), item.getOwnerEmail());
        BigDecimal balance = movementSupport.recordMedicationMovement(item, input.movement_type(),
                input.quantity(), input.movement_date(), input.supplier(), input.reference(),
                input.notes(), input.camp_reference(), input.livestock_id());
        item.setQuantity(balance.doubleValue());
        item.setUpdatedAt(new Date());
        stockRepository.save(item);
        return Map.of("status", "success", "movement",
                movementRepository.findByMedicationStockIdOrderByMovementDateDescCreatedAtDesc(id).stream()
                        .findFirst().map(this::movementJson).orElse(Map.of()),
                "current_quantity", balance, "unit", item.getUnit());
    }

    private MedicationStock requireOwned(String id, String email, HttpSession session) {
        MedicationStock item = stockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication stock item not found"));
        if (!"ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && (item.getOwnerEmail() == null || !item.getOwnerEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own medication stock");
        }
        return item;
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access medication inventory");
        }
    }

    private void validate(MedicationStock input) {
        if (input == null || input.getProductName() == null || input.getProductName().isBlank()
                || input.getBatchNumber() == null || input.getBatchNumber().isBlank()
                || input.getUnit() == null || input.getUnit().isBlank()
                || input.getExpiryDate() == null || input.getExpiryDate().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Product name, batch number, quantity unit and expiry date are required");
        }
        if (!Double.isFinite(input.getQuantity()) || input.getQuantity() < 0
                || !Double.isFinite(input.getLowStockThreshold()) || input.getLowStockThreshold() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quantity and low-stock threshold must be finite, non-negative numbers");
        }
        try { LocalDate.parse(input.getExpiryDate()); }
        catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must use YYYY-MM-DD");
        }
        try {
            BigDecimal.valueOf(input.getQuantity()).setScale(3, java.math.RoundingMode.UNNECESSARY);
            BigDecimal.valueOf(input.getLowStockThreshold()).setScale(3, java.math.RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Medication quantities support at most three decimal places");
        }
    }

    private void validateMovement(MovementInput input) {
        if (input == null || input.movement_type() == null || input.movement_type().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Movement type is required");
        }
        String type = input.movement_type().trim().toUpperCase(Locale.ROOT);
        if ("OPENING".equals(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Opening movements are created with the stock item");
        }
        movementSupport.deltaFor(type, input.quantity());
        if (input.reference() != null && input.reference().length() > 180
                || input.notes() != null && input.notes().length() > 2000
                || input.camp_reference() != null && input.camp_reference().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Movement details exceed the supported length");
        }
    }

    private void validateAnimalOwner(String livestockId, String ownerEmail) {
        if (livestockId == null || livestockId.isBlank()) return;
        Livestock animal = livestockRepository.findById(livestockId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String animalOwner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (animalOwner == null || !animalOwner.equalsIgnoreCase(ownerEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Movement animal must belong to the same farm");
        }
    }

    private Map<String, Object> toJson(MedicationStock item, double currentQuantity) {
        LocalDate expiry = LocalDate.parse(item.getExpiryDate());
        LocalDate today = LocalDate.now();
        boolean expired = expiry.isBefore(today);
        boolean expiringSoon = !expired && !expiry.isAfter(today.plusDays(30));
        boolean lowStock = currentQuantity <= item.getLowStockThreshold();
        String status = expired ? "EXPIRED" : expiringSoon ? "EXPIRING_SOON" : lowStock ? "LOW_STOCK" : "OK";
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", item.getId());
        json.put("product_name", item.getProductName());
        json.put("batch_number", item.getBatchNumber());
        json.put("quantity", currentQuantity);
        json.put("unit", item.getUnit());
        json.put("expiry_date", item.getExpiryDate());
        json.put("supplier", item.getSupplier());
        json.put("low_stock_threshold", item.getLowStockThreshold());
        json.put("owner_email", item.getOwnerEmail());
        json.put("created_at", item.getCreatedAt());
        json.put("updated_at", item.getUpdatedAt());
        json.put("is_expired", expired);
        json.put("is_expiring_soon", expiringSoon);
        json.put("is_low_stock", lowStock);
        json.put("status", status);
        return json;
    }

    private Map<String, Object> movementJson(InventoryMovement movement) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", movement.getId());
        result.put("movement_type", movement.getMovementType());
        result.put("quantity_delta", movement.getQuantityDelta());
        result.put("movement_date", movement.getMovementDate());
        result.put("supplier", movement.getSupplier());
        result.put("reference", movement.getReference());
        result.put("notes", movement.getNotes());
        result.put("camp_reference", movement.getCampReference());
        result.put("livestock_id", movement.getLivestockId());
        result.put("created_at", movement.getCreatedAt());
        return result;
    }

    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record MovementInput(String movement_type, BigDecimal quantity, String movement_date,
            String supplier, String reference, String notes, String camp_reference, String livestock_id) {}
}
