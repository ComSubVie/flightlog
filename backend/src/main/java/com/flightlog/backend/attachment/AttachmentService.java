package com.flightlog.backend.attachment;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.security.AccessPolicy;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AttachmentService {
    private static final String TARGET_NOT_FOUND = "Target entity not found";
    private static final String ATTACHMENT_NOT_FOUND = "Attachment not found";

    private final AttachmentRepository attachmentRepository;
    private final FlightRepository flightRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public AttachmentService(AttachmentRepository attachmentRepository, FlightRepository flightRepository,
            MaintenanceRepository maintenanceRepository, AccessPolicy accessPolicy, AuditService auditService) {
        this.attachmentRepository = attachmentRepository;
        this.flightRepository = flightRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AttachmentResponse> list(String entityType, Long entityId, int page, int size) {
        EntityType targetType = AttachmentRules.parseTargetType(entityType);
        requireTarget(targetType, entityId);
        var pageable = PageParameters.pageable(page, size);
        String pathName = AttachmentRules.targetPathName(targetType);
        return PageResponse.from(
                attachmentRepository.findByTargetTypeAndTargetIdOrderByIdAsc(targetType, entityId, pageable),
                attachment -> AttachmentResponse.from(attachment, pathName));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public AttachmentResponse upload(String entityType, Long entityId, String kindText, MultipartFile file) {
        EntityType targetType = AttachmentRules.parseTargetType(entityType);
        AttachmentKind kind = AttachmentRules.parseKind(kindText);
        requireManageTarget(targetType, entityId);
        byte[] content = readContent(file);
        AttachmentRules.ValidatedAttachment validated = AttachmentRules.validate(kind, file.getOriginalFilename(),
                file.getContentType(), content);
        Attachment attachment = attachmentRepository.save(new Attachment(targetType, entityId, kind, validated,
                content));
        auditService.record(targetType, entityId, "ATTACHMENT_UPLOADED",
                "Attachment uploaded: " + validated.filename());
        return AttachmentResponse.from(attachment, AttachmentRules.targetPathName(targetType));
    }

    private byte[] readContent(MultipartFile file) {
        if (file == null) {
            throw ApiException.badRequest("Attachment file must not be empty");
        }
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw ApiException.badRequest("Attachment could not be read");
        }
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public AttachmentDownload download(String entityType, Long entityId, Long attachmentId) {
        EntityType targetType = AttachmentRules.parseTargetType(entityType);
        requireTarget(targetType, entityId);
        Attachment attachment = findAttachment(targetType, entityId, attachmentId);
        return new AttachmentDownload(attachment.getFilename(), attachment.getContentType(),
                attachment.getKind(), attachment.getContent());
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public void delete(String entityType, Long entityId, Long attachmentId) {
        EntityType targetType = AttachmentRules.parseTargetType(entityType);
        requireManageTarget(targetType, entityId);
        Attachment attachment = findAttachment(targetType, entityId, attachmentId);
        auditService.record(targetType, entityId, "ATTACHMENT_REMOVED",
                "Attachment removed: " + attachment.getFilename());
        attachmentRepository.delete(attachment);
    }

    private Object requireTarget(EntityType targetType, Long entityId) {
        if (targetType == EntityType.FLIGHT) {
            return flightRepository.findById(entityId)
                    .orElseThrow(() -> ApiException.notFound(TARGET_NOT_FOUND));
        }
        return maintenanceRepository.findById(entityId)
                .orElseThrow(() -> ApiException.notFound(TARGET_NOT_FOUND));
    }

    private void requireManageTarget(EntityType targetType, Long entityId) {
        Object target = requireTarget(targetType, entityId);
        boolean allowed = targetType == EntityType.FLIGHT
                ? accessPolicy.canManagePilot(((Flight) target).getPilot().getId())
                : canManageMaintenance((MaintenanceEntry) target);
        if (!allowed) {
            throw new AccessDeniedException("Pilot management access is required");
        }
    }

    private boolean canManageMaintenance(MaintenanceEntry entry) {
        return entry.getModel().getPilots().stream()
                .anyMatch(pilot -> accessPolicy.canManagePilot(pilot.getId()));
    }

    private Attachment findAttachment(EntityType targetType, Long entityId, Long attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .filter(attachment -> attachment.getTargetType() == targetType
                        && attachment.getTargetId().equals(entityId))
                .orElseThrow(() -> ApiException.notFound(ATTACHMENT_NOT_FOUND));
    }

    public record AttachmentDownload(String filename, String contentType, AttachmentKind kind, byte[] content) {
    }
}
