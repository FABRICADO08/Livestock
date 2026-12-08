package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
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
@RequestMapping("/api/inventory")
public class FarmInventoryItemController {
    private final FarmInventoryItemRepository items;
    private final InventoryMovementRepository movements;
    private final InventoryMovementSupport movementSupport;
    private final MedicationStockRepository medications;
    private final LivestockRepository livestock;
    private final AuthSupport auth;

    public FarmInventoryItemController(FarmInventoryItemRepository items,
            InventoryMovementRepository movements, InventoryMovementSupport movementSupport,
            MedicationStockRepository medications, LivestockRepository livestock, AuthSupport auth) {
        this.items = items;
        this.movements = movements;
        this.movementSupport = movementSupport;
        this.medications = medications;
        this.livestock = livestock;
        this.auth = auth;
    }

    @GetMapping("/items")
    public List<Map<String, Object>> list(HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        List<FarmInventoryItem> visible = "ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                ? items.findByActiveTrue() : items.findByOwnerEmailIgnoreCaseAndActiveTrue(email);
        return visible.stream().map(this::itemJson).toList();
    }

    @PostMapping("/items")
    @Transactional
    public Map<String, Object> create(@RequestBody InventoryItemInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        validateItem(input);
        FarmInventoryItem item = new FarmInventoryItem();
        item.setOwnerEmail(email);
        item.setItemType(input.item_type().trim().toUpperCase(Locale.ROOT));
        item.setName(input.name().trim());
        item.setBatchNumber(blankToNull(input.batch_number()));
        item.setUnit(input.unit().trim());
        item.setReorderLevel(normalizeNonNegative(input.reorder_level(), "Reorder level"));
        item.setSupplier(blankToNull(input.supplier()));
        item.setExpiryDate(blankToNull(input.expiry_date()));
        item.setActive(true);
        item = items.save(item);

        BigDecimal opening = normalizeNonNegative(input.opening_quantity(), "Opening quantity");
        if (opening.signum() > 0) {
            movementSupport.recordFarmItemMovement(item, "OPENING", opening,
                    input.opening_date(), item.getSupplier(), "Opening balance",
                    "Initial stock quantity", null, null);
        }
        return itemJson(item);
    }

    @PutMapping("/items/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable String id,
            @RequestBody InventoryItemInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        FarmInventoryItem item = requireOwned(id, email, session);
        if (!item.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived inventory items cannot be edited");
        validateItem(input);
        if (input.current_quantity() != null) {
            BigDecimal desired = normalizeNonNegative(input.current_quantity(), "Current quantity");
            BigDecimal current = movementSupport.farmItemBalance(id);
            BigDecimal delta = desired.subtract(current);
            if (delta.signum() != 0) {
                movementSupport.recordFarmItemMovement(item, "ADJUSTMENT", delta,
                        LocalDate.now().toString(), input.supplier(), "Manual stock adjustment",
                        "Quantity adjusted through the inventory editor", null, null);
            }
        }
        item.setItemType(input.item_type().trim().toUpperCase(Locale.ROOT));
        item.setName(input.name().trim());
        item.setBatchNumber(blankToNull(input.batch_number()));
        item.setUnit(input.unit().trim());
        item.setReorderLevel(normalizeNonNegative(input.reorder_level(), "Reorder level"));
        item.setSupplier(blankToNull(input.supplier()));
        item.setExpiryDate(blankToNull(input.expiry_date()));
        item.setUpdatedAt(new Date());
        return itemJson(items.save(item));
    }

    @DeleteMapping("/items/{id}")
    @Transactional
    public Map<String, Object> archive(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        FarmInventoryItem item = requireOwned(id, email, session);
        item.setActive(false);
        item.setUpdatedAt(new Date());
        items.save(item);
        return Map.of("success", true, "message", "Inventory item archived; movement history is retained");
    }

    @GetMapping("/items/{id}/movements")
    public Map<String, Object> listMovements(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        FarmInventoryItem item = requireOwned(id, email, session);
        return Map.of("movements", movements.findByFarmInventoryItemIdOrderByMovementDateDescCreatedAtDesc(id)
                .stream().map(this::movementJson).toList(),
                "current_quantity", movementSupport.farmItemBalance(id), "unit", item.getUnit());
    }

    @PostMapping("/items/{id}/movements")
    @Transactional
    public Map<String, Object> addMovement(@PathVariable String id,
            @RequestBody MovementInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        FarmInventoryItem item = requireOwned(id, email, session);
        if (!item.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived inventory items cannot receive movements");
        validateMovement(input);
        validateAnimalOwner(input.livestock_id(), item.getOwnerEmail());
        InventoryMovement movement = movementSupport.recordFarmItemMovement(item, input.movement_type(),
                input.quantity(), input.movement_date(), input.supplier(), input.reference(),
                input.notes(), input.camp_reference(), input.livestock_id());
        item.setUpdatedAt(new Date());
        items.save(item);
        BigDecimal balance = movementSupport.farmItemBalance(id);
        return Map.of("success", true, "movement", movementJson(movement),
                "current_quantity", balance, "unit", item.getUnit());
    }

    @GetMapping("/alerts")
    public Map<String, Object> alerts(HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        List<Map<String, Object>> result = new ArrayList<>();
        list(session).stream().filter(item -> !"OK".equals(item.get("status"))).forEach(result::add);
        List<MedicationStock> stock = "ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                ? medications.findByActiveTrue() : medications.findByOwnerEmailIgnoreCaseAndActiveTrue(email);
        for (MedicationStock medication : stock) {
            BigDecimal current = movementSupport.medicationBalance(medication);
            Map<String, Object> alert = medicationAlertJson(medication, current.doubleValue());
            if (!"OK".equals(alert.get("status"))) result.add(alert);
        }
        return Map.of("alerts", result, "alert_count", result.size());
    }

    private FarmInventoryItem requireOwned(String id, String email, HttpSession session) {
        FarmInventoryItem item = items.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory item not found"));
        if (!"ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && !item.getOwnerEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own farm inventory");
        }
        return item;
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access farm inventory");
        }
    }

    private void validateItem(InventoryItemInput input) {
        if (input == null || input.item_type() == null
                || !List.of("FEED", "CONSUMABLE").contains(input.item_type().trim().toUpperCase(Locale.ROOT))) {
            throw badRequest("Item type must be FEED or CONSUMABLE");
        }
        if (input.name() == null || input.name().isBlank() || input.name().trim().length() > 180) {
            throw badRequest("Item name is required and must be at most 180 characters");
        }
        if (input.unit() == null || input.unit().isBlank() || input.unit().trim().length() > 32) {
            throw badRequest("Unit is required and must be at most 32 characters");
        }
        normalizeNonNegative(input.reorder_level(), "Reorder level");
        if (input.batch_number() != null && input.batch_number().length() > 100
                || input.supplier() != null && input.supplier().length() > 255) {
            throw badRequest("Batch or supplier details exceed the supported length");
        }
        if (blankToNull(input.expiry_date()) != null) parseDate(input.expiry_date(), "expiry_date");
        if (input.opening_quantity() != null) normalizeNonNegative(input.opening_quantity(), "Opening quantity");
        if (input.current_quantity() != null) normalizeNonNegative(input.current_quantity(), "Current quantity");
    }

    private void validateMovement(MovementInput input) {
        if (input == null || input.movement_type() == null || input.movement_type().isBlank()) {
            throw badRequest("Movement type is required");
        }
        String type = input.movement_type().trim().toUpperCase(Locale.ROOT);
        if ("OPENING".equals(type)) throw badRequest("Opening movements are created with the inventory item");
        movementSupport.deltaFor(type, input.quantity());
        if (input.reference() != null && input.reference().length() > 180
                || input.notes() != null && input.notes().length() > 2000
                || input.camp_reference() != null && input.camp_reference().length() > 120
                || input.supplier() != null && input.supplier().length() > 255) {
            throw badRequest("Movement details exceed the supported length");
        }
    }

    private void validateAnimalOwner(String livestockId, String ownerEmail) {
        if (livestockId == null || livestockId.isBlank()) return;
        Livestock animal = livestock.findById(livestockId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        String animalOwner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (animalOwner == null || !animalOwner.equalsIgnoreCase(ownerEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Feed usage animal must belong to the same farm");
        }
    }

    private BigDecimal normalizeNonNegative(BigDecimal value, String label) {
        if (value == null) return BigDecimal.ZERO.setScale(3);
        BigDecimal normalized;
        try { normalized = value.setScale(3, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw badRequest(label + " supports at most three decimal places"); }
        if (normalized.signum() < 0 || normalized.precision() - normalized.scale() > 11) {
            throw badRequest(label + " must be non-negative and within the supported maximum");
        }
        return normalized;
    }

    private LocalDate parseDate(String value, String field) {
        try { return LocalDate.parse(value.trim()); }
        catch (DateTimeParseException ex) { throw badRequest(field + " must use YYYY-MM-DD"); }
    }

    private Map<String, Object> itemJson(FarmInventoryItem item) {
        BigDecimal current = movementSupport.farmItemBalance(item.getId());
        LocalDate today = LocalDate.now();
        LocalDate expiry = item.getExpiryDate() == null ? null : parseDate(item.getExpiryDate(), "expiry_date");
        boolean expired = expiry != null && expiry.isBefore(today);
        boolean expiringSoon = expiry != null && !expired && !expiry.isAfter(today.plusDays(30));
        boolean lowStock = current.compareTo(item.getReorderLevel()) <= 0;
        String status = expired ? "EXPIRED" : expiringSoon ? "EXPIRING_SOON" : lowStock ? "LOW_STOCK" : "OK";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.getId());
        result.put("item_type", item.getItemType());
        result.put("name", item.getName());
        result.put("batch_number", item.getBatchNumber());
        result.put("unit", item.getUnit());
        result.put("current_quantity", current);
        result.put("reorder_level", item.getReorderLevel());
        result.put("supplier", item.getSupplier());
        result.put("expiry_date", item.getExpiryDate());
        result.put("owner_email", item.getOwnerEmail());
        result.put("is_low_stock", lowStock);
        result.put("is_expired", expired);
        result.put("is_expiring_soon", expiringSoon);
        result.put("status", status);
        return result;
    }

    private Map<String, Object> medicationAlertJson(MedicationStock item, double currentQuantity) {
        LocalDate expiry = parseDate(item.getExpiryDate(), "expiry_date");
        LocalDate today = LocalDate.now();
        boolean expired = expiry.isBefore(today);
        boolean expiringSoon = !expired && !expiry.isAfter(today.plusDays(30));
        boolean lowStock = currentQuantity <= item.getLowStockThreshold();
        String status = expired ? "EXPIRED" : expiringSoon ? "EXPIRING_SOON" : lowStock ? "LOW_STOCK" : "OK";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.getId());
        result.put("item_type", "MEDICINE");
        result.put("name", item.getProductName());
        result.put("batch_number", item.getBatchNumber());
        result.put("unit", item.getUnit());
        result.put("current_quantity", currentQuantity);
        result.put("reorder_level", item.getLowStockThreshold());
        result.put("supplier", item.getSupplier());
        result.put("expiry_date", item.getExpiryDate());
        result.put("owner_email", item.getOwnerEmail());
        result.put("is_low_stock", lowStock);
        result.put("is_expired", expired);
        result.put("is_expiring_soon", expiringSoon);
        result.put("status", status);
        return result;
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
    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record InventoryItemInput(String item_type, String name, String batch_number, String unit,
            BigDecimal opening_quantity, BigDecimal current_quantity, BigDecimal reorder_level,
            String supplier, String expiry_date, String opening_date) {}
    public record MovementInput(String movement_type, BigDecimal quantity, String movement_date,
            String supplier, String reference, String notes, String camp_reference, String livestock_id) {}
}
