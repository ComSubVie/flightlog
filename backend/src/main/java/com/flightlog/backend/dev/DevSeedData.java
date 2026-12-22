package com.flightlog.backend.dev;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record DevSeedData(List<User> users, List<Pilot> pilots, List<Model> models, List<Battery> batteries,
        List<Airfield> airfields, List<Flight> flights) {
    public record User(String key, String username, String password, UserRole role, String name, String email) {
        public User {
            name = name == null || name.isBlank() ? username : name;
            email = email == null || email.isBlank() ? null : email;
        }
    }

    public record Pilot(String key, String name, String description, String registration, List<String> managerKeys) {
    }

    public record Model(String key, String name, LocalDate buildDate, ModelStatus status, ModelType type,
            List<String> pilotKeys, Object wingspanMm, Object lengthMm,
            @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = StrictDecimalDeserializer.class)
            BigDecimal weightGrams,
            String manufacturer, String sourceUrl, String notes) {
        public com.flightlog.backend.model.ModelMetadata.Input metadataInput() {
            return new com.flightlog.backend.model.ModelMetadata.Input(
                    wingspanMm, lengthMm, weightGrams, manufacturer, sourceUrl, notes);
        }
    }

    public static final class StrictDecimalDeserializer
            extends com.fasterxml.jackson.databind.JsonDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(com.fasterxml.jackson.core.JsonParser parser,
                com.fasterxml.jackson.databind.DeserializationContext context) throws java.io.IOException {
            com.fasterxml.jackson.core.JsonToken token = parser.currentToken();
            if (token == com.fasterxml.jackson.core.JsonToken.VALUE_NUMBER_INT
                    || token == com.fasterxml.jackson.core.JsonToken.VALUE_NUMBER_FLOAT) {
                return parser.getDecimalValue();
            }
            if (token == com.fasterxml.jackson.core.JsonToken.VALUE_NULL) {
                return null;
            }
            throw com.fasterxml.jackson.databind.exc.MismatchedInputException.from(parser, BigDecimal.class,
                    "Weight must be a JSON number");
        }
    }

    public record Battery(String key, String pilotKey, List<String> pilotKeys, String name, Integer cellCount,
            BigDecimal capacity, BigDecimal cRating, Integer cycles, LocalDate purchaseDate, BatteryStatus status) {
    }

    public record Airfield(String key, String name, Double latitude, Double longitude) {
    }

    public record Flight(String key, @JsonUnwrapped FlightReferences references,
            @JsonUnwrapped FlightDetails details) {
    }

    public record FlightReferences(String pilotKey, String airfieldKey, String modelKey, List<String> batteryKeys) {
    }

    public record FlightDetails(Instant takeoffAt, Integer durationSeconds, Integer takeoffLandingCount,
            String event) {
        public FlightDetails {
            takeoffLandingCount = takeoffLandingCount == null ? 1 : takeoffLandingCount;
        }
    }
}
