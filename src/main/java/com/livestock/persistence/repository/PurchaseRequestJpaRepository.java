package com.livestock.persistence.repository;

import com.livestock.persistence.entity.PurchaseRequestEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseRequestJpaRepository extends JpaRepository<PurchaseRequestEntity, String> {
    List<PurchaseRequestEntity> findByStatus(String status);
    List<PurchaseRequestEntity> findByBuyerEmailIgnoreCase(String buyerEmail);
    List<PurchaseRequestEntity> findBySellerEmailIgnoreCase(String sellerEmail);
    List<PurchaseRequestEntity> findByLivestockIdAndStatus(String livestockId, String status);
    boolean existsByLivestockIdAndStatus(String livestockId, String status);
    boolean existsByLivestockIdAndBuyerEmailIgnoreCaseAndStatus(String livestockId, String buyerEmail, String status);
}
