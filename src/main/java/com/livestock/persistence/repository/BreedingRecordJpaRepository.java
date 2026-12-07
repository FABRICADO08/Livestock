package com.livestock.persistence.repository;

import com.livestock.persistence.entity.BreedingRecordEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BreedingRecordJpaRepository extends JpaRepository<BreedingRecordEntity, String> {
    List<BreedingRecordEntity> findByLivestockIdOrderByEventDateDesc(String livestockId);
    List<BreedingRecordEntity> findByEventTypeAndExpectedBirthDateIsNotNull(String eventType);
}
