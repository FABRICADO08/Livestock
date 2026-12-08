package com.livestock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class InventoryMovementSupportTests {
    @Test
    void derivesCurrentStockFromReceiptsUsageAdjustmentsAndWastage() {
        InventoryMovementRepository repository = mock(InventoryMovementRepository.class);
        InventoryMovementSupport support = new InventoryMovementSupport(repository);
        when(repository.findByFarmInventoryItemIdOrderByMovementDateAscCreatedAtAsc("feed-1"))
                .thenReturn(List.of(
                        movement("RECEIPT", "10.000"),
                        movement("USAGE", "-2.000"),
                        movement("ADJUSTMENT", "0.500"),
                        movement("WASTAGE", "-1.000")));

        assertEquals(new BigDecimal("7.500"), support.farmItemBalance("feed-1"));
    }

    @Test
    void recordsMedicationUsageAsNegativeDeltaAndReturnsNewBalance() {
        InventoryMovementRepository repository = mock(InventoryMovementRepository.class);
        InventoryMovementSupport support = new InventoryMovementSupport(repository);
        MedicationStock medication = new MedicationStock();
        medication.setId("med-1");
        medication.setOwnerEmail("farm@example.com");
        medication.setQuantity(10);
        when(repository.findByMedicationStockIdOrderByMovementDateAscCreatedAtAsc("med-1"))
                .thenReturn(List.of(movement("OPENING", "10.000")));
        when(repository.save(any(InventoryMovement.class))).thenAnswer(call -> call.getArgument(0));

        BigDecimal balance = support.recordMedicationMovement(medication, "USAGE",
                new BigDecimal("2.500"), "2026-12-01", "Vet supplier", "Treatment", "Dose used", null, "animal-1");

        assertEquals(new BigDecimal("7.500"), balance);
        org.mockito.ArgumentCaptor<InventoryMovement> captor =
                org.mockito.ArgumentCaptor.forClass(InventoryMovement.class);
        verify(repository).save(captor.capture());
        assertEquals(new BigDecimal("-2.500"), captor.getValue().getQuantityDelta());
        assertEquals("animal-1", captor.getValue().getLivestockId());
    }

    @Test
    void refusesUsageThatWouldMakeStockNegative() {
        InventoryMovementRepository repository = mock(InventoryMovementRepository.class);
        InventoryMovementSupport support = new InventoryMovementSupport(repository);
        when(repository.findByFarmInventoryItemIdOrderByMovementDateAscCreatedAtAsc("feed-1"))
                .thenReturn(List.of(movement("OPENING", "2.000")));
        FarmInventoryItem item = new FarmInventoryItem();
        item.setId("feed-1");
        item.setOwnerEmail("farm@example.com");

        assertThrows(ResponseStatusException.class, () -> support.recordFarmItemMovement(item, "USAGE",
                new BigDecimal("3.000"), "2026-12-01", null, null, null, null, null));
        verify(repository, never()).save(any(InventoryMovement.class));
    }

    @Test
    void validatesMovementSignsAndThreeDecimalPrecision() {
        InventoryMovementSupport support = new InventoryMovementSupport(mock(InventoryMovementRepository.class));
        assertEquals(new BigDecimal("2.500"), support.deltaFor("RECEIPT", new BigDecimal("2.500")));
        assertEquals(new BigDecimal("-1.250"), support.deltaFor("USAGE", new BigDecimal("1.250")));
        assertEquals(new BigDecimal("-0.500"), support.deltaFor("ADJUSTMENT", new BigDecimal("-0.500")));
        assertThrows(ResponseStatusException.class,
                () -> support.deltaFor("USAGE", new BigDecimal("-1.000")));
        assertThrows(ResponseStatusException.class,
                () -> support.deltaFor("RECEIPT", new BigDecimal("1.2345")));
    }

    private InventoryMovement movement(String type, String delta) {
        InventoryMovement movement = new InventoryMovement();
        movement.setMovementType(type);
        movement.setQuantityDelta(new BigDecimal(delta));
        movement.setMovementDate("2026-12-01");
        return movement;
    }
}
