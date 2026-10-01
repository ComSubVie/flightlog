package com.flightlog.backend.battery;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record BatteryRequest(@NotNull Long pilotId, @NotBlank @Size(max = 120) String name,
        @NotNull @Positive Integer cellCount, @NotNull @DecimalMin("0.01") BigDecimal capacity,
        @NotNull @DecimalMin("0.01") BigDecimal cRating, @NotNull LocalDate purchaseDate) {
}