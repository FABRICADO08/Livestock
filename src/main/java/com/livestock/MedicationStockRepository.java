package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationStockRepository extends JpaRepository<MedicationStock, String> {
    List<MedicationStock> findByOwnerEmailIgnoreCase(String ownerEmail);
    List<MedicationStock> findByOwnerEmailIgnoreCaseAndActiveTrue(String ownerEmail);
    List<MedicationStock> findByActiveTrue();
}
