package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmInventoryItemRepository extends JpaRepository<FarmInventoryItem, String> {
    List<FarmInventoryItem> findByOwnerEmailIgnoreCaseAndActiveTrue(String ownerEmail);
    List<FarmInventoryItem> findByActiveTrue();
}
