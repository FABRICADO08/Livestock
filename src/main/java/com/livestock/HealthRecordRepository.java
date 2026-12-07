package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthRecordRepository extends JpaRepository<HealthRecord, String> {

    List<HealthRecord> findByLivestockId(String livestockId);

    void deleteByLivestockId(String livestockId);
}
