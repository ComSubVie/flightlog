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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "FlightLog API", version = "1.0.0"), servers = @Server(url = "/"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfiguration {
    private static final int CONFLICT_STATUS = 409;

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

    @Bean
    OpenApiCustomizer compatibilitySchemaSemantics() {
        return openApi -> {
            Map<String, Schema> schemas = openApi.getComponents().getSchemas();
            for (String schemaName : Set.of("ModelRequest", "ModelUpdateRequest", "ModelResponse")) {
                makeNullableReference(schemas.get(schemaName), "batteryCompatibility");
            }
            for (String schemaName : Set.of("BatteryCompatibilityRequest", "BatteryCompatibilityResponse",
                    "BatteryRequest", "BatteryResponse")) {
                boolean battery = schemaName.equals("BatteryRequest") || schemaName.equals("BatteryResponse");
                makePositiveDecimal(schemas.get(schemaName), battery
                        ? "weightGrams" : "minWeightGrams");
                if (!battery) {
                    makePositiveDecimal(schemas.get(schemaName), "maxWeightGrams");
                }
            }
            makeNullableEnum(schemas.get("FlightRequest"), "batteryConnectionMode");
            makeNullableEnum(schemas.get("FlightResponse"), "batteryConnectionMode");
            makeNullableEnum(schemas.get("FlightRecord"), "batteryConnectionMode");
            makeNullableReference(schemas.get("FlightImportPreviewResponse"), "scope");
            makeNullableReference(schemas.get("AirfieldResponse"), "aeroclub");
            makeNullableReference(schemas.get("AirfieldRecord"), "aeroclub");
            makeNullableReference(schemas.get("AirfieldExpectation"), "state");
        };
    }

    private void makeNullableReference(Schema<?> owner, String propertyName) {
        Schema<?> property = property(owner, propertyName);
        if (property == null || property.get$ref() == null) {
            return;
        }
        Schema<Object> reference = new Schema<>();
        reference.set$ref(property.get$ref());
        Schema<Object> nullValue = new Schema<>();
        nullValue.setTypes(Set.of("null"));
        property.set$ref(null);
        property.setTypes(null);
        property.setAnyOf(List.of(reference, nullValue));
    }

    private void makePositiveDecimal(Schema<?> owner, String propertyName) {
        Schema<?> property = property(owner, propertyName);
        if (property == null) {
            return;
        }
        Schema<Object> zeroOrLess = new Schema<>();
        zeroOrLess.setMaximum(BigDecimal.ZERO);
        Schema<Object> positiveNumber = new Schema<>();
        positiveNumber.setTypes(Set.of("number"));
        positiveNumber.setNot(zeroOrLess);
        Schema<Object> nullValue = new Schema<>();
        nullValue.setTypes(Set.of("null"));
        property.setNot(null);
        property.setTypes(null);
        property.setMinimum(BigDecimal.ZERO);
        property.setAnyOf(List.of(positiveNumber, nullValue));
    }

    private void makeNullableEnum(Schema<?> owner, String propertyName) {
        Schema<?> property = property(owner, propertyName);
        if (property == null || property.getEnum() == null || property.getEnum().contains(null)) {
            return;
        }
        appendNullEnumValue(property);
    }

    private <T> void appendNullEnumValue(Schema<T> property) {
        List<T> values = new ArrayList<>(property.getEnum());
        values.add(null);
        property.setEnum(values);
    }

    private Schema<?> property(Schema<?> owner, String propertyName) {
        if (owner == null || owner.getProperties() == null) {
            return null;
        }
        Object value = owner.getProperties().get(propertyName);
        return value instanceof Schema<?> schema ? schema : null;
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
            case 403 -> "Insufficient authorization";
            case 404 -> "Resource not found";
            case CONFLICT_STATUS -> "Conflict";
            default -> throw new IllegalArgumentException("Unsupported documented API error status: " + code);
        };
    }
}