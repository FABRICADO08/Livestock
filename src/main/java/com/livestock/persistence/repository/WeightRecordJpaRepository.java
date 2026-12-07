package com.livestock.persistence.repository;

import com.livestock.persistence.entity.WeightRecordEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeightRecordJpaRepository extends JpaRepository<WeightRecordEntity, String> {
    List<WeightRecordEntity> findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(String livestockId);
    Optional<WeightRecordEntity> findByIdAndLivestockId(String id, String livestockId);
}
