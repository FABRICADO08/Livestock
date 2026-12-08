package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, String> {
    List<InventoryMovement> findByFarmInventoryItemIdOrderByMovementDateAscCreatedAtAsc(String itemId);
    List<InventoryMovement> findByFarmInventoryItemIdOrderByMovementDateDescCreatedAtDesc(String itemId);
    List<InventoryMovement> findByMedicationStockIdOrderByMovementDateAscCreatedAtAsc(String medicationId);
    List<InventoryMovement> findByMedicationStockIdOrderByMovementDateDescCreatedAtDesc(String medicationId);
    boolean existsByFarmInventoryItemId(String itemId);
    boolean existsByMedicationStockId(String medicationId);
}
