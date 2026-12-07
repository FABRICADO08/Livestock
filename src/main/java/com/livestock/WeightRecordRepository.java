package com.livestock;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeightRecordRepository extends JpaRepository<WeightRecord, String> {

    List<WeightRecord> findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(String livestockId);

    Optional<WeightRecord> findByIdAndLivestockId(String id, String livestockId);
}
