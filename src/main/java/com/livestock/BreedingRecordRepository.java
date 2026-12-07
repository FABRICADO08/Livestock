package com.livestock;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface BreedingRecordRepository extends MongoRepository<BreedingRecord, String> {
    List<BreedingRecord> findByLivestockId(String livestockId);
}
