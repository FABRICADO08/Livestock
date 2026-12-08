package com.livestock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthRecordAuditRepository extends JpaRepository<HealthRecordAudit, String> {
    List<HealthRecordAudit> findByRecordIdOrderByChangedAtDesc(String recordId);
}
