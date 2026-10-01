package com.flightlog.backend.audit;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditEntryRepository auditRepository;
    private final AccessPolicy accessPolicy;

    public AuditService(AuditEntryRepository auditRepository, AccessPolicy accessPolicy) {
        this.auditRepository = auditRepository;
        this.accessPolicy = accessPolicy;
    }

    public void record(EntityType type, Long entityId, String action, String summary) {
        var actor = accessPolicy.currentUser();
        String username = actor == null ? "system" : actor.getUsername();
        record(type, entityId, action, summary, username);
    }

    public void record(EntityType type, Long entityId, String action, String summary, String actorUsername) {
        auditRepository.save(new AuditEntry(type, entityId, actorUsername, action, summary));
    }

    @PreAuthorize("isAuthenticated()")
    public PageResponse<AuditResponse> list(EntityType type, Long entityId, int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(auditRepository.findByEntityTypeAndEntityId(type, entityId, pageable),
                AuditResponse::from);
    }
}