package com.flightlog.backend.flight;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

@Schema(requiredProperties = {
        "pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt", "durationSeconds"
})
@ValidAirfieldReferencePresence
public class FlightRequest {
    @NotNull
    private Long pilotId;

    @Schema(types = {"integer", "null"})
    private Long airfieldId;

    @NotNull
    private Long modelId;

    @NotNull
    @Schema(description = "Battery IDs; an empty array is allowed.")
    private Set<@NotNull Long> batteryIds;

    @NotNull
    @Schema(description = "Rounded to the nearest microsecond before overlap checks and storage. "
            + "Half-microseconds round toward the later instant.")
    private Instant takeoffAt;

    @NotNull
    @Positive
    @Schema(minimum = "1")
    private Integer durationSeconds;

    @PositiveTakeoffLandingCount
    @Schema(types = {"integer", "null"}, minimum = "1", maximum = "2147483647", defaultValue = "1")
    private Object takeoffLandingCount;

    @Size(max = 2000)
    @Schema(types = {"string", "null"})
    private String event;

    @Schema(types = {"string", "null"},
            description = "SERIES or PARALLEL. Omission or null preserves legacy unspecified mode, including "
                    + "multi-battery requests; compatibility and parallel-layout mismatches are advisory.")
    private BatteryConnectionMode batteryConnectionMode;

    private boolean airfieldIdPresent;

    @JsonProperty("pilotId")
    public Long pilotId() {
        return pilotId;
    }

    @JsonProperty("airfieldId")
    public Long airfieldId() {
        return airfieldId;
    }

    @JsonProperty("modelId")
    public Long modelId() {
        return modelId;
    }

    @JsonProperty("batteryIds")
    public Set<Long> batteryIds() {
        return batteryIds;
    }

    @JsonProperty("takeoffAt")
    public Instant takeoffAt() {
        return takeoffAt;
    }

    @JsonProperty("durationSeconds")
    public Integer durationSeconds() {
        return durationSeconds;
    }

    @JsonProperty("takeoffLandingCount")
    public Object takeoffLandingCount() {
        return takeoffLandingCount;
    }

    @JsonProperty("event")
    public String event() {
        return event;
    }

    @JsonProperty("batteryConnectionMode")
    public BatteryConnectionMode batteryConnectionMode() {
        return batteryConnectionMode;
    }

    public boolean airfieldIdPresent() {
        return airfieldIdPresent;
    }

    @JsonSetter("pilotId")
    public void setPilotId(Long value) {
        pilotId = value;
    }

    @JsonSetter("airfieldId")
    public void setAirfieldId(Long value) {
        airfieldIdPresent = true;
        airfieldId = value;
    }

    @JsonSetter("modelId")
    public void setModelId(Long value) {
        modelId = value;
    }

    @JsonSetter("batteryIds")
    public void setBatteryIds(Set<@NotNull Long> value) {
        batteryIds = value;
    }

    @JsonSetter("takeoffAt")
    public void setTakeoffAt(Instant value) {
        takeoffAt = value;
    }

    @JsonSetter("durationSeconds")
    public void setDurationSeconds(Integer value) {
        durationSeconds = value;
    }

    @JsonSetter("takeoffLandingCount")
    public void setTakeoffLandingCount(Object value) {
        takeoffLandingCount = value;
    }

    @JsonSetter("event")
    public void setEvent(String value) {
        event = value;
    }

    @JsonSetter("batteryConnectionMode")
    public void setBatteryConnectionMode(BatteryConnectionMode value) {
        batteryConnectionMode = value;
    }

    public Integer normalizedTakeoffLandingCount() {
        return takeoffLandingCount == null ? 1 : (Integer) takeoffLandingCount;
    }
}
