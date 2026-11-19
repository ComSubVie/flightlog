package com.flightlog.backend.audit;

import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, Long> {
    Page<AuditEntry> findByEntityTypeAndEntityId(EntityType entityType, Long entityId, Pageable pageable);

    @Query("""
            select entry from AuditEntry entry
            where entry.entityType = :entityType and entry.entityId = :entityId
            and (entry.historicalTargetKey is null or entry.historicalTargetKey = :targetKey)
            """)
    Page<AuditEntry> findForFlightTarget(@Param("entityType") EntityType entityType, @Param("entityId") Long entityId,
            @Param("targetKey") String targetKey, Pageable pageable);

    java.util.List<AuditEntry> findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(
            EntityType entityType, Long entityId);
}