package com.livestock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryMovementSupport {
    private final InventoryMovementRepository movements;

    public InventoryMovementSupport(InventoryMovementRepository movements) {
        this.movements = movements;
    }

    public BigDecimal medicationBalance(MedicationStock stock) {
        List<InventoryMovement> ledger = movements
                .findByMedicationStockIdOrderByMovementDateAscCreatedAtAsc(stock.getId());
        if (ledger.isEmpty()) {
            return BigDecimal.valueOf(stock.getQuantity()).setScale(3, RoundingMode.HALF_UP);
        }
        return sum(ledger);
    }

    public BigDecimal farmItemBalance(String itemId) {
        return sum(movements.findByFarmInventoryItemIdOrderByMovementDateAscCreatedAtAsc(itemId));
    }

    public boolean hasMedicationMovements(String medicationId) {
        return movements.existsByMedicationStockId(medicationId);
    }

    public BigDecimal recordMedicationMovement(MedicationStock stock, String movementType,
            BigDecimal quantity, String movementDate, String supplier, String reference, String notes,
            String campReference, String livestockId) {
        BigDecimal delta = deltaFor(movementType, quantity);
        BigDecimal next = medicationBalance(stock).add(delta).setScale(3, RoundingMode.UNNECESSARY);
        ensureNonNegative(next);
        InventoryMovement movement = createMovement(movementType, delta, movementDate,
                stock.getOwnerEmail(), supplier, reference, notes, campReference, livestockId);
        movement.setMedicationStockId(stock.getId());
        movements.save(movement);
        return next;
    }

    public InventoryMovement recordFarmItemMovement(FarmInventoryItem item, String movementType,
            BigDecimal quantity, String movementDate, String supplier, String reference, String notes,
            String campReference, String livestockId) {
        BigDecimal delta = deltaFor(movementType, quantity);
        BigDecimal next = farmItemBalance(item.getId()).add(delta).setScale(3, RoundingMode.UNNECESSARY);
        ensureNonNegative(next);
        InventoryMovement movement = createMovement(movementType, delta, movementDate,
                item.getOwnerEmail(), supplier, reference, notes, campReference, livestockId);
        movement.setFarmInventoryItemId(item.getId());
        return movements.save(movement);
    }

    public BigDecimal deltaFor(String movementType, BigDecimal quantity) {
        if (quantity == null) throw badRequest("Movement quantity is required");
        String type = movementType == null ? "" : movementType.trim().toUpperCase(Locale.ROOT);
        if (!List.of("OPENING", "RECEIPT", "USAGE", "ADJUSTMENT", "WASTAGE").contains(type)) {
            throw badRequest("Movement type must be OPENING, RECEIPT, USAGE, ADJUSTMENT or WASTAGE");
        }
        BigDecimal normalized;
        try { normalized = quantity.setScale(3, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw badRequest("Stock quantities support at most three decimal places"); }
        if (normalized.precision() - normalized.scale() > 11) {
            throw badRequest("Movement quantity exceeds the supported maximum");
        }
        if ("ADJUSTMENT".equals(type)) {
            if (normalized.signum() == 0) throw badRequest("Adjustment quantity cannot be zero");
            return normalized;
        }
        if (normalized.signum() <= 0) {
            throw badRequest("Receipt, opening, usage and wastage quantities must be greater than zero");
        }
        return ("USAGE".equals(type) || "WASTAGE".equals(type)) ? normalized.negate() : normalized;
    }

    private InventoryMovement createMovement(String movementType, BigDecimal delta, String movementDate,
            String ownerEmail, String supplier, String reference, String notes,
            String campReference, String livestockId) {
        String date = movementDate == null || movementDate.isBlank()
                ? LocalDate.now().toString() : movementDate.trim();
        try { LocalDate.parse(date); }
        catch (DateTimeParseException ex) { throw badRequest("Movement date must use YYYY-MM-DD"); }
        InventoryMovement movement = new InventoryMovement();
        movement.setOwnerEmail(ownerEmail);
        movement.setMovementType(movementType.trim().toUpperCase(Locale.ROOT));
        movement.setQuantityDelta(delta);
        movement.setMovementDate(date);
        movement.setSupplier(blankToNull(supplier));
        movement.setReference(blankToNull(reference));
        movement.setNotes(blankToNull(notes));
        movement.setCampReference(blankToNull(campReference));
        movement.setLivestockId(blankToNull(livestockId));
        return movement;
    }

    private BigDecimal sum(List<InventoryMovement> values) {
        return values.stream().map(InventoryMovement::getQuantityDelta)
                .reduce(BigDecimal.ZERO.setScale(3), BigDecimal::add);
    }

    private void ensureNonNegative(BigDecimal balance) {
        if (balance.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This movement would make available stock negative");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
