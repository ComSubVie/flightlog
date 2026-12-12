package com.flightlog.backend.datatransfer;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

@Component
class BackupExportOpenApiCustomizer implements OpenApiCustomizer {
    private static final String BACKUP_PATH = "/api/data-transfers/backup";

    @Override
    public void customise(OpenAPI openApi) {
        addDownloadHeaders(openApi);
        removeInapplicableBadRequest(openApi);
        makeModelGuideNullable(openApi);
        constrainHistoricalTargetRemoved(openApi);
    }

    private void removeInapplicableBadRequest(OpenAPI openApi) {
        Optional.ofNullable(openApi.getPaths())
                .map(paths -> paths.get(BACKUP_PATH))
                .map(PathItem::getGet)
                .map(Operation::getResponses)
                .ifPresent(responses -> responses.remove("400"));
    }

    private void addDownloadHeaders(OpenAPI openApi) {
        Optional.ofNullable(openApi.getPaths())
                .map(paths -> paths.get(BACKUP_PATH))
                .map(PathItem::getGet)
                .map(Operation::getResponses)
                .map(responses -> responses.get("200"))
                .ifPresent(this::addDownloadHeaders);
    }

    private void addDownloadHeaders(ApiResponse success) {
        success.setDescription("Complete version-1 JSON backup");
        if (success.getContent() != null) {
            success.getContent().remove("*/*");
        }
        success.addHeaderObject(HttpHeaders.CONTENT_DISPOSITION, new Header()
                .description("Safe timestamped JSON attachment filename.")
                .schema(new StringSchema())
                .example("attachment; filename=\"flightlog-backup-20261117T142100Z.json\""));
        success.addHeaderObject(HttpHeaders.CACHE_CONTROL, new Header()
                .description("The response is never stored by caches.")
                .schema(new StringSchema())
                .example("no-store"));
    }

    private void makeModelGuideNullable(OpenAPI openApi) {
        Optional.ofNullable(openApi.getComponents())
                .map(components -> components.getSchemas())
                .map(schemas -> schemas.get("ModelRecord"))
                .filter(modelRecord -> modelRecord.getProperties() != null)
                .ifPresent(this::makeModelGuideNullable);
    }

    private void makeModelGuideNullable(Schema<?> modelRecord) {
        Schema<?> compatibility = new ComposedSchema()
                .addAnyOfItem(new Schema<>().$ref("#/components/schemas/BatteryCompatibilityResponse"))
                .addAnyOfItem(new Schema<>().types(Set.of("null")));
        modelRecord.addProperty("batteryCompatibility", compatibility);
    }

    private void constrainHistoricalTargetRemoved(OpenAPI openApi) {
        Optional.ofNullable(openApi.getComponents())
                .map(components -> components.getSchemas())
                .map(schemas -> schemas.get("HistoricalTargetRecord"))
                .filter(target -> target.getProperties() != null)
                .ifPresent(target -> {
                    Schema<Boolean> removed = new Schema<>();
                    removed.setTypes(Set.of("boolean"));
                    removed.setDescription(
                            "True only when this typed target is intentionally retained as removed.");
                    removed.setEnum(List.of(Boolean.TRUE));
                    target.addProperty("removed", removed);
                });
    }
}
