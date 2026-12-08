package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BreedingRecordRepository extends JpaRepository<BreedingRecord, String> {
    List<BreedingRecord> findByLivestockId(String livestockId);
}
