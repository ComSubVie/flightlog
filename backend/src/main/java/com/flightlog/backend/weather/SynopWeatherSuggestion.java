package com.flightlog.backend.weather;

import com.flightlog.backend.flight.WeatherCategory;

public record SynopWeatherSuggestion(WeatherCategory weatherCategory, String stationName, String observedAt) {
    public static SynopWeatherSuggestion none() {
        return new SynopWeatherSuggestion(null, null, null);
    }
}
