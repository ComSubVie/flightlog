package com.flightlog.backend.model;

import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.common.web.ApiException;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

public final class ModelMetadata {
    public static final int MILLIMETRE_MAX = Integer.MAX_VALUE;
    public static final int MANUFACTURER_MAX_LENGTH = 120;
    public static final int SOURCE_URL_MAX_LENGTH = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH;
    public static final int NOTES_MAX_LENGTH = 2000;

    private ModelMetadata() {
    }

    public record Input(Object wingspanMm, Object lengthMm, BigDecimal weightGrams,
            String manufacturer, String sourceUrl, String notes) {
    }

    public record Values(Integer wingspanMm, Integer lengthMm, BigDecimal weightGrams,
            String manufacturer, String sourceUrl, String notes) {
    }

    public static Values normalize(Input input) {
        return new Values(
                parseMillimetres(input.wingspanMm(), "wingspanMm", "Wingspan"),
                parseMillimetres(input.lengthMm(), "lengthMm", "Length"),
                validateWeight(input.weightGrams()),
                normalizeText(input.manufacturer(), MANUFACTURER_MAX_LENGTH, "manufacturer", "Manufacturer"),
                normalizeSourceUrl(input.sourceUrl()),
                normalizeText(input.notes(), NOTES_MAX_LENGTH, "notes", "Notes"));
    }

    private static Integer parseMillimetres(Object value, String field, String label) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof Integer millimetres)) {
            throw ApiException.badRequest(label + " must be a whole number from 1 through " + MILLIMETRE_MAX,
                    field, "Must be a whole number from 1 through " + MILLIMETRE_MAX);
        }
        if (millimetres < 1) {
            throw ApiException.badRequest(label + " must be between 1 and " + MILLIMETRE_MAX + " millimetres",
                    field, "Must be between 1 and " + MILLIMETRE_MAX);
        }
        return millimetres;
    }

    private static BigDecimal validateWeight(BigDecimal value) {
        if (value != null && value.signum() <= 0) {
            throw ApiException.badRequest("Weight must be greater than zero grams", "weightGrams",
                    "Must be greater than zero");
        }
        return value;
    }

    private static String normalizeText(String value, int maxLength, String field, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw ApiException.badRequest(label + " must be at most " + maxLength + " characters",
                    field, "Must be at most " + maxLength + " characters");
        }
        return trimmed;
    }

    public static String normalizeSourceUrl(String value) {
        try {
            return AirfieldMetadata.normalizeAirfieldWebsiteUrl(value);
        } catch (ApiException exception) {
            throw ApiException.badRequest("Source URL must be an absolute HTTP(S) URL with a domain-name host "
                    + "and no credentials", "sourceUrl", exception.getMessage());
        }
    }

    @Component
    static final class ModelWeightSchemaCustomizer implements OpenApiCustomizer {
        private static final Set<String> SCHEMAS = Set.of("ModelRequest", "ModelUpdateRequest",
                "ModelResponse", "ModelRecord");

        @Override
        public void customise(OpenAPI openApi) {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            for (String name : SCHEMAS) {
                Schema<?> property = weightProperty(openApi.getComponents().getSchemas().get(name));
                if (property != null) {
                    makePositiveDecimal(property);
                }
            }
        }

        private Schema<?> weightProperty(Schema<?> owner) {
            if (owner == null || owner.getProperties() == null) {
                return null;
            }
            Object value = owner.getProperties().get("weightGrams");
            return value instanceof Schema<?> schema ? schema : null;
        }

        private void makePositiveDecimal(Schema<?> property) {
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
    }

    public static final class StrictDecimalDeserializer extends ValueDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
                return parser.getDecimalValue();
            }
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            return context.reportInputMismatch(BigDecimal.class, "Weight must be a JSON number");
        }
    }
}
