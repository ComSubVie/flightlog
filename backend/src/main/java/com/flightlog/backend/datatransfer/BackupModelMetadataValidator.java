package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.flightlog.backend.model.ModelMetadata;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;

final class BackupModelMetadataValidator {
    private BackupModelMetadataValidator() {
    }

    static void validate(BackupDocument document) {
        for (BackupDocument.ModelRecord model : document.models()) {
            ModelMetadata.normalize(new ModelMetadata.Input(model.wingspanMm(), model.lengthMm(),
                    model.weightGrams(), model.manufacturer(), model.sourceUrl(), model.notes()));
        }
    }

    static final class StrictIntegerDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.currentToken() == JsonToken.VALUE_NULL) {
                return null;
            }
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
                throw MismatchedInputException.from(parser, Integer.class, "Millimetres must be a JSON integer");
            }
            try {
                BigInteger value = parser.getBigIntegerValue();
                return value.intValueExact();
            } catch (ArithmeticException exception) {
                throw MismatchedInputException.from(parser, Integer.class,
                        "Millimetres must be an integer from 1 to 2147483647");
            }
        }
    }

    static final class StrictDecimalDeserializer extends JsonDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.currentToken() == JsonToken.VALUE_NULL) {
                return null;
            }
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT
                    && parser.currentToken() != JsonToken.VALUE_NUMBER_FLOAT) {
                throw MismatchedInputException.from(parser, BigDecimal.class, "Weight must be a JSON number");
            }
            return parser.getDecimalValue();
        }
    }

    static final class StrictTextDeserializer extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.currentToken() == JsonToken.VALUE_NULL) {
                return null;
            }
            if (parser.currentToken() != JsonToken.VALUE_STRING) {
                throw MismatchedInputException.from(parser, String.class, "Text must be a JSON string");
            }
            return parser.getText();
        }
    }
}
