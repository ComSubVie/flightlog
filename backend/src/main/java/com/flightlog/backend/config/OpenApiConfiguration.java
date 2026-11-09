package com.flightlog.backend.config;

import com.flightlog.backend.common.web.BinaryImageResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.NoContentResponse;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.ArrayList;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "FlightLog API", version = "1.0.0"), servers = @Server(url = "/"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfiguration {
    private static final int CONFLICT_STATUS = 409;
    private static final String RESPONSE_SCHEMA_SUFFIX = "Response";

    @Bean
    OpenApiCustomizer alwaysPresentResponseFields() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            openApi.getComponents().getSchemas().forEach((name, schema) -> {
                if (name.endsWith(RESPONSE_SCHEMA_SUFFIX) && schema.getProperties() != null) {
                    schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
                }
            });
        };
    }

    @Bean
    OperationCustomizer applicableApiErrors() {
        return (operation, handlerMethod) -> {
            int[] errorCodes = documentedErrorCodes(handlerMethod.getMethodAnnotation(SuccessfulResponse.class),
                    handlerMethod.getMethodAnnotation(CreatedResponse.class),
                    handlerMethod.getMethodAnnotation(NoContentResponse.class),
                    handlerMethod.getMethodAnnotation(BinaryImageResponse.class));
            if (errorCodes.length == 0) {
                return operation;
            }
            if (operation.getResponses() == null) {
                operation.setResponses(new io.swagger.v3.oas.models.responses.ApiResponses());
            }
            for (int code : errorCodes) {
                operation.getResponses().addApiResponse(Integer.toString(code),
                        new ApiResponse().description(errorDescription(code)).content(
                                new Content().addMediaType("application/json",
                                        new MediaType().schema(new Schema<>().$ref(
                                                "#/components/schemas/ApiErrorResponse")))));
            }
            return operation;
        };
    }

    private int[] documentedErrorCodes(SuccessfulResponse successful, CreatedResponse created,
            NoContentResponse noContent, BinaryImageResponse binaryImage) {
        if (successful != null) {
            return successful.errors();
        }
        if (created != null) {
            return created.errors();
        }
        if (noContent != null) {
            return noContent.errors();
        }
        return binaryImage == null ? new int[0] : binaryImage.errors();
    }

    private String errorDescription(int code) {
        return switch (code) {
            case 404 -> "Resource not found";
            case CONFLICT_STATUS -> "Conflict";
            default -> throw new IllegalArgumentException("Unsupported documented API error status: " + code);
        };
    }
}