package com.livestock.persistence.repository;

import com.livestock.persistence.entity.HealthRecordEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthRecordJpaRepository extends JpaRepository<HealthRecordEntity, String> {
    List<HealthRecordEntity> findByLivestockIdOrderByRecordDateDesc(String livestockId);
    List<HealthRecordEntity> findByNextDueDateIsNotNull();
}
