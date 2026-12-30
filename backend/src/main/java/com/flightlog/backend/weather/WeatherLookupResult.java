package com.flightlog.backend.weather;

public record WeatherLookupResult(WeatherSuggestionResponse suggestion, boolean rateLimited) {
    public static WeatherLookupResult unavailable() {
        return new WeatherLookupResult(WeatherSuggestionResponse.unavailable(), false);
    }

    public static WeatherLookupResult rateLimitedLookup() {
        return new WeatherLookupResult(WeatherSuggestionResponse.unavailable(), true);
    }
}
