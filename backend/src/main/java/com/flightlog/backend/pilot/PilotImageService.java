package com.flightlog.backend.pilot;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.model.ModelImageProcessor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PilotImageService {
    private static final MediaType PLACEHOLDER_MEDIA_TYPE = MediaType.valueOf("image/svg+xml");

    private final PilotService pilotService;
    private final PilotImageRepository imageRepository;
    private final ModelImageProcessor imageProcessor;
    private final PilotDefaultImage defaultImage;
    private final AuditService auditService;

    public PilotImageService(PilotService pilotService, PilotImageRepository imageRepository,
            ModelImageProcessor imageProcessor, PilotDefaultImage defaultImage, AuditService auditService) {
        this.pilotService = pilotService;
        this.imageRepository = imageRepository;
        this.imageProcessor = imageProcessor;
        this.defaultImage = defaultImage;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public PilotResponse upload(Long id, byte[] source) {
        Pilot pilot = pilotService.findManageablePilot(id);
        byte[] normalized = imageProcessor.normalize(source);
        imageRepository.findByPilotId(id).ifPresentOrElse(image -> image.setContent(normalized),
                () -> imageRepository.save(new PilotImage(pilot, normalized)));
        auditService.record(EntityType.PILOT, id, "PILOT_IMAGE_UPLOADED", "Pilot image uploaded");
        return pilotService.toResponse(pilot);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PilotImageContent get(Long id) {
        pilotService.findPilot(id);
        return imageRepository.findByPilotId(id)
                .map(image -> new PilotImageContent(image.getContent(), MediaType.IMAGE_PNG))
                .orElseGet(() -> new PilotImageContent(defaultImage.bytes(), PLACEHOLDER_MEDIA_TYPE));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public PilotResponse delete(Long id) {
        Pilot pilot = pilotService.findManageablePilot(id);
        imageRepository.deleteByPilotId(id);
        auditService.record(EntityType.PILOT, id, "PILOT_IMAGE_REMOVED", "Pilot image removed");
        return pilotService.toResponse(pilot);
    }

    public record PilotImageContent(byte[] content, MediaType mediaType) {
    }
}
