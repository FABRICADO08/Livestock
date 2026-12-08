package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmTransactionRepository extends JpaRepository<FarmTransaction, String> {
    List<FarmTransaction> findByOwnerEmailIgnoreCaseOrderByTransactionDateDescCreatedAtDesc(String ownerEmail);
    List<FarmTransaction> findByLivestockIdOrderByTransactionDateDescCreatedAtDesc(String livestockId);
}
