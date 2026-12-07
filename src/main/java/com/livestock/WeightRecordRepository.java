package com.livestock;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface WeightRecordRepository extends MongoRepository<WeightRecord, String> {

    List<WeightRecord> findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(String livestockId);

    Optional<WeightRecord> findByIdAndLivestockId(String id, String livestockId);
}
