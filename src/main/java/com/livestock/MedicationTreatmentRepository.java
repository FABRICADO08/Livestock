package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationTreatmentRepository extends JpaRepository<MedicationTreatment, String> {
    List<MedicationTreatment> findByLivestockId(String livestockId);
    boolean existsByHealthRecordId(String healthRecordId);
    boolean existsByProductId(String productId);
    boolean existsByLivestockId(String livestockId);
    List<MedicationTreatment> findByOwnerEmailIgnoreCase(String ownerEmail);
}
