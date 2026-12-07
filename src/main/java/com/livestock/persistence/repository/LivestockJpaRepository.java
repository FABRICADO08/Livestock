package com.livestock.persistence.repository;

import com.livestock.persistence.entity.LivestockEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LivestockJpaRepository extends JpaRepository<LivestockEntity, String>,
        JpaSpecificationExecutor<LivestockEntity> {
    boolean existsByIdTagNormalized(String normalizedTag);
    boolean existsByRfidTagNormalized(String normalizedTag);
}
