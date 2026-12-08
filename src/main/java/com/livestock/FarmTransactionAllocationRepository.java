package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmTransactionAllocationRepository extends JpaRepository<FarmTransactionAllocation, String> {
    List<FarmTransactionAllocation> findByTransactionIdOrderByCreatedAtAsc(String transactionId);
    List<FarmTransactionAllocation> findByLivestockIdOrderByCreatedAtDesc(String livestockId);
    void deleteByTransactionId(String transactionId);
    boolean existsByLivestockId(String livestockId);
}
