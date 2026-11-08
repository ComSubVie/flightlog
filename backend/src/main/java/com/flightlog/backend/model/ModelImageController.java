package com.flightlog.backend.model;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/models/{id}/image")
@Tag(name = "Models")
@ProtectedApi
public class ModelImageController {
    private final ModelImageService imageService;

    public ModelImageController(ModelImageService imageService) {
        this.imageService = imageService;
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadModelImage",
            summary = "Upload a custom model image as JPEG or PNG (assigned manager or administrator)",
            description = "The required multipart file must be JPEG or PNG, no larger than 5 MiB. Source image "
                    + "dimensions may not exceed 4096 pixels per side or 16 megapixels total.")
    @SuccessfulResponse
    public ModelResponse upload(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        try {
            return imageService.upload(id, file.getBytes());
        } catch (IOException exception) {
            throw ApiException.badRequest("Image could not be read");
        }
    }

    @GetMapping(produces = {"image/png", "image/svg+xml"})
    @Operation(operationId = "getModelImage",
            summary = "Get the custom model image, or the default image for the model type")
    @ApiResponse(responseCode = "200", description = "Model image", content = {
            @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/svg+xml", schema = @Schema(type = "string", format = "binary"))})
    public ResponseEntity<byte[]> get(@PathVariable Long id) {
        ModelImageContent image = imageService.get(id);
        return ResponseEntity.ok().contentType(image.mediaType()).cacheControl(CacheControl.noCache())
                .body(image.content());
    }

    @DeleteMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "deleteModelImage",
            summary = "Remove the custom model image and restore the type default (assigned manager or administrator)")
    @SuccessfulResponse
    public ModelResponse delete(@PathVariable Long id) {
        return imageService.delete(id);
    }
}
