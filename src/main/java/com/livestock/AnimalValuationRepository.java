package com.livestock;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnimalValuationRepository extends JpaRepository<AnimalValuation, String> {
    List<AnimalValuation> findByLivestockIdOrderByValuationDateDescCreatedAtDesc(String livestockId);
    Optional<AnimalValuation> findByIdAndLivestockId(String id, String livestockId);
}
