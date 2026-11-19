package com.flightlog.backend.audit;

import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, Long> {
    Page<AuditEntry> findByEntityTypeAndEntityId(EntityType entityType, Long entityId, Pageable pageable);

    java.util.List<AuditEntry> findAllByEntityTypeAndEntityId(EntityType entityType, Long entityId);
}