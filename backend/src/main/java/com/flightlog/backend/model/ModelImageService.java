package com.flightlog.backend.model;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModelImageService {
    private static final MediaType DEFAULT_MEDIA_TYPE = MediaType.valueOf("image/svg+xml");

    private final ModelService modelService;
    private final ModelImageRepository imageRepository;
    private final ModelImageProcessor imageProcessor;
    private final ModelDefaultImages defaultImages;
    private final AuditService auditService;

    public ModelImageService(ModelService modelService, ModelImageRepository imageRepository,
            ModelImageProcessor imageProcessor, ModelDefaultImages defaultImages, AuditService auditService) {
        this.modelService = modelService;
        this.imageRepository = imageRepository;
        this.imageProcessor = imageProcessor;
        this.defaultImages = defaultImages;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse upload(Long id, byte[] source) {
        AircraftModel model = modelService.findManageableModel(id);
        byte[] normalized = imageProcessor.normalize(source);
        imageRepository.findByModelId(id).ifPresentOrElse(image -> image.setContent(normalized),
                () -> imageRepository.save(new ModelImage(model, normalized)));
        auditService.record(EntityType.MODEL, id, "MODEL_IMAGE_UPLOADED", "Model image uploaded");
        return modelService.toResponse(model);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public ModelImageContent get(Long id) {
        AircraftModel model = modelService.findModel(id);
        return imageRepository.findByModelId(id)
                .map(image -> new ModelImageContent(image.getContent(), MediaType.IMAGE_PNG))
                .orElseGet(() -> new ModelImageContent(defaultImages.forType(model.getType()), DEFAULT_MEDIA_TYPE));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse delete(Long id) {
        AircraftModel model = modelService.findManageableModel(id);
        imageRepository.deleteByModelId(id);
        auditService.record(EntityType.MODEL, id, "MODEL_IMAGE_REMOVED", "Model image removed");
        return modelService.toResponse(model);
    }
}
