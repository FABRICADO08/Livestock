package com.livestock;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationProductRepository extends JpaRepository<MedicationProduct, String> {
    List<MedicationProduct> findByOwnerEmailIgnoreCaseOrderByProductNameAsc(String ownerEmail);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MedicationProduct p where p.id = :id")
    Optional<MedicationProduct> findByIdForUpdate(@Param("id") String id);
}
