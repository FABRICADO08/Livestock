package com.livestock.persistence.repository;

import com.livestock.persistence.entity.AnimalPhotoEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnimalPhotoJpaRepository extends JpaRepository<AnimalPhotoEntity, String> {
    List<AnimalPhotoEntity> findByLivestockId(String livestockId);
    Optional<AnimalPhotoEntity> findByIdAndLivestockId(String id, String livestockId);
}
