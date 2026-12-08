package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationProductRepository extends JpaRepository<MedicationProduct, String> {
    List<MedicationProduct> findByOwnerEmailIgnoreCaseOrderByProductNameAsc(String ownerEmail);
}
