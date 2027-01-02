package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.weather.GeosphereWeatherClient;
import com.flightlog.backend.weather.WeatherLookupResult;
import com.flightlog.backend.weather.WeatherSuggestionResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GeosphereWeatherClientTest {
    private static final String STATION_PATH = "/v1/station/historical/klima-v2-10min/filter";
    private static final String OBSERVATION_PATH = "/v1/station/historical/klima-v2-10min";
    private static final String OBSERVATION_QUERY_PREFIX =
            "parameters=tl,ff,dd,ffx,p,rf,so&start=2026-01-02T10:10&end=2026-01-02T10:10&station_ids=";
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final List<StubServer> servers = new CopyOnWriteArrayList<>();

    @AfterEach
    void stopServers() {
        servers.forEach(StubServer::stop);
        servers.clear();
    }

    @Test
    void usesExactStationAndObservationUrlsAndMapsValues() {
        Instant now = Instant.parse("2026-01-02T10:00:00Z");
        MutableClock clock = new MutableClock(now);
        String stationJson = stationResponse(
                station("station-1", "Station One", 48.0, 16.0));
        String observationJson = weatherObservation("2026-01-02T10:10:00+00:00",
                data("12.25"), data("1.125"), data("359.6"), data("2.5"), data("1013.25"), data("55.55"),
                data("123.5"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH) && "is_active=true".equals(query)
                ? StubResponse.json(200, stationJson)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observationJson)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        Instant takeoff = OffsetDateTime.parse("2026-01-02T11:19:59+01:00").toInstant();
        WeatherSuggestionResponse response = client.suggest(48.0, 16.0, takeoff);

        assertTrue(response.available());
        assertEquals("Station One", response.stationName());
        assertEquals("2026-01-02T10:10:00+00:00", response.observedAt());
        assertDecimal("12.3", response.temperatureCelsius());
        assertDecimal("4.1", response.windSpeedKmh());
        assertDecimal("9.0", response.windGustKmh());
        assertEquals(0, response.windDirectionDegrees());
        assertDecimal("1013.3", response.airPressureHpa());
        assertDecimal("55.6", response.humidityPercent());
        assertEquals(124, response.sunDurationSeconds());
        assertEquals(2, stub.requests().size());
        assertNoTawesRequests(stub);
        RecordedRequest stationRequest = stub.requests().get(0);
        assertEquals("GET", stationRequest.method());
        assertEquals(STATION_PATH, stationRequest.path());
        assertEquals("is_active=true", stationRequest.query());
        RecordedRequest observationRequest = stub.requests().get(1);
        assertEquals("GET", observationRequest.method());
        assertEquals(OBSERVATION_PATH, observationRequest.path());
        assertEquals(OBSERVATION_QUERY_PREFIX + "station-1", observationRequest.query());
    }

    @Test
    void truncatesTakeoffToUtcTenMinuteBoundary() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stationJson = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> expectedTimestamp = new AtomicReference<>("2026-01-02T10:00:00Z");
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return StubResponse.json(200, stationJson);
            }
            if (path.equals(OBSERVATION_PATH)) {
                return StubResponse.json(200, observationResponse(expectedTimestamp.get(),
                        data("10.0"), data("1.0"), data("90.0"), data("1.5")));
            }
            return StubResponse.json(404, "{}");
        });
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        client.suggest(48.0, 16.0, Instant.parse("2026-01-02T10:09:59Z"));
        assertEquals("parameters=tl,ff,dd,ffx,p,rf,so&start=2026-01-02T10:00&end=2026-01-02T10:00"
                + "&station_ids=station-1", stub.requests().get(1).query());
        expectedTimestamp.set("2026-01-02T10:10:00Z");
        client.suggest(48.0, 16.0, Instant.parse("2026-01-02T10:10:00Z"));
        assertEquals(3, stub.requests().size());
        assertEquals(OBSERVATION_QUERY_PREFIX + "station-1", stub.requests().get(2).query());
    }

    @Test
    void selectsNearestStationWithinFiftyKilometersInclusive() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        double closerLongitude = Math.toDegrees(10.0 / EARTH_RADIUS_KM);
        double fartherLongitude = Math.toDegrees(30.0 / EARTH_RADIUS_KM);
        String stations = stationResponse(
                station("farther", "Farther Station", 0.0, fartherLongitude),
                station("closer", "Closer Station", 0.0, closerLongitude));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"), data("1.5"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        WeatherSuggestionResponse response = client.suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));

        assertTrue(response.available());
        assertEquals("Closer Station", response.stationName());
        assertEquals(OBSERVATION_QUERY_PREFIX + "closer", stub.requests().get(1).query());
    }

    @Test
    void acceptsInclusiveFiftyKilometerBoundaryAndRejectsJustBeyond() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        double boundaryLongitude = Math.toDegrees(50.0 / EARTH_RADIUS_KM);
        double beyondLongitude = Math.toDegrees(50.00001 / EARTH_RADIUS_KM);
        String boundaryStations = stationResponse(station("boundary", "Boundary Station", 0.0, boundaryLongitude));
        String beyondStations = stationResponse(station("beyond", "Beyond Station", 0.0, beyondLongitude));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"), data("1.5"));
        AtomicReference<Boolean> useBoundary = new AtomicReference<>(true);
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, useBoundary.get() ? boundaryStations : beyondStations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient boundaryClient = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        WeatherSuggestionResponse boundary = boundaryClient
                .suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));
        assertTrue(boundary.available());
        assertEquals("Boundary Station", boundary.stationName());

        useBoundary.set(false);
        GeosphereWeatherClient beyondClient = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        WeatherSuggestionResponse beyond = beyondClient
                .suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));
        assertUnavailable(beyond);
    }

    @Test
    void cachesSuccessfulStationListForOneHour() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"), data("1.5"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");
        assertTrue(client.suggest(48.0, 16.0, takeoff).available());
        assertTrue(client.suggest(48.0, 16.0, takeoff).available());
        assertEquals(1, stationRequestCount(stub));
        clock.set(Instant.parse("2026-01-02T10:59:59Z"));
        assertTrue(client.suggest(48.0, 16.0, takeoff).available());
        assertEquals(1, stationRequestCount(stub));
        clock.set(Instant.parse("2026-01-02T11:00:01Z"));
        assertTrue(client.suggest(48.0, 16.0, takeoff).available());
        assertEquals(2, stationRequestCount(stub));
    }

    @Test
    void doesNotCacheFailedStationLoadAndDoesNotRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"), data("1.5"));
        AtomicInteger stationCalls = new AtomicInteger();
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return stationCalls.incrementAndGet() == 1
                        ? StubResponse.json(500, "{\"error\":\"unavailable\"}")
                        : StubResponse.json(200, stations);
            }
            if (path.equals(OBSERVATION_PATH)) {
                return StubResponse.json(200, observation);
            }
            return StubResponse.json(404, "{}");
        });
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        assertUnavailable(client.suggest(48.0, 16.0, takeoff));
        assertEquals(1, stationRequestCount(stub));
        assertTrue(client.suggest(48.0, 16.0, takeoff).available());
        assertEquals(2, stationRequestCount(stub));
    }

    @Test
    void returnsUnavailableForNonSuccessAndMalformedProviderResponsesWithoutRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<StubResponse> observation = new AtomicReference<>(StubResponse.json(500, "{}"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? observation.get()
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        assertUnavailable(client.suggest(48.0, 16.0, takeoff));
        assertEquals(1, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "not-json"));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));
        assertEquals(2, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "{\"timestamps\":[]}"));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));
        assertEquals(3, observationRequestCount(stub));

        AtomicReference<StubResponse> stationsResponse = new AtomicReference<>(StubResponse.json(200, "not-json"));
        StubServer malformedStub = server((path, query) -> path.equals(STATION_PATH)
                ? stationsResponse.get()
                : StubResponse.json(404, "{}"));
        GeosphereWeatherClient malformedClient = new GeosphereWeatherClient(malformedStub.baseUrl(), 5000, clock);
        assertUnavailable(malformedClient.suggest(48.0, 16.0, takeoff));
        assertEquals(1, stationRequestCount(malformedStub));
    }

    @Test
    void boundsRequestsWithFiveSecondTimeoutAndDoesNotRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"), data("1.5"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? new StubResponse(200, observation, 8000)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        long started = System.nanoTime();

        WeatherSuggestionResponse response = client
                .suggest(48.0, 16.0, Instant.parse("2026-01-02T10:15:00Z"));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
        assertUnavailable(response);
        assertEquals(1, observationRequestCount(stub));
        assertTrue(elapsed.toMillis() >= 4500,
                "The request timeout fired before the configured 5 seconds: " + elapsed);
        assertTrue(elapsed.toMillis() < 7500,
                "The request timeout did not bound the request near 5 seconds: " + elapsed);
    }

    @Test
    void returnsNullsForAbsentOrNullParametersAndUnavailableWhenNoParameterIsUsable() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(observationResponse(
                "2026-01-02T10:10:00+00:00",
                data("10.25"), data("null"), data(""), null));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        WeatherSuggestionResponse partial = client.suggest(48.0, 16.0, takeoff);
        assertTrue(partial.available());
        assertEquals("Station One", partial.stationName());
        assertEquals("2026-01-02T10:10:00+00:00", partial.observedAt());
        assertDecimal("10.3", partial.temperatureCelsius());
        assertNull(partial.windSpeedKmh());
        assertNull(partial.windGustKmh());
        assertNull(partial.windDirectionDegrees());
        assertNull(partial.airPressureHpa());
        assertNull(partial.humidityPercent());
        assertNull(partial.sunDurationSeconds());

        observation.set(observationResponse("2026-01-02T10:10:00+00:00",
                data("null"), data(""), null, null, data("null"), data(""), null));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(observationResponse("2026-01-02T10:10:00+00:00",
                data("null"), data(""), null, null));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(observationResponse("2026-01-02T10:10:00+00:00",
                data("10.0"), data("\"1.0\""), null, null));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(observationResponse("2026-01-02T10:20:00+00:00",
                data("10.0"), null, null, null));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(observationResponse("2026-01-02T10:10:00+00:00",
                null, null, null, null, data("1013.2"), data("55.5"), data("30.4")));
        WeatherSuggestionResponse measured = client.suggest(48.0, 16.0, takeoff);
        assertTrue(measured.available());
        assertNull(measured.temperatureCelsius());
        assertDecimal("1013.2", measured.airPressureHpa());
        assertDecimal("55.5", measured.humidityPercent());
        assertEquals(30, measured.sunDurationSeconds());
    }

    @Test
    void selectsTheNearestTopLevelStationAndIgnoresNestedSubStations() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String nested = station("nested", "Nested Station", 0.0, 0.0);
        double fartherLongitude = Math.toDegrees(40.0 / EARTH_RADIUS_KM);
        double closerLongitude = Math.toDegrees(20.0 / EARTH_RADIUS_KM);
        String stations = stationResponse(
                stationWithSubStations("top-far", "Top Far Station", 0.0, fartherLongitude, nested),
                stationWithSubStations("top-near", "Top Near Station", 0.0, closerLongitude, nested));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("10.0"),
                data("1.5"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        WeatherSuggestionResponse response = client.suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));

        assertTrue(response.available());
        assertEquals("Top Near Station", response.stationName());
        assertEquals(OBSERVATION_QUERY_PREFIX + "top-near", stub.requests().get(1).query());
    }

    @Test
    void roundsPressureHumidityAndSunDurationHalfUpAndTreatsOutOfRangeValuesAsNull() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(weatherObservation(
                "2026-01-02T10:10:00Z", null, null, null, null,
                data("999.95"), data("99.95"), data("599.5")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        WeatherSuggestionResponse rounded = client.suggest(48.0, 16.0, takeoff);
        assertTrue(rounded.available());
        assertDecimal("1000.0", rounded.airPressureHpa());
        assertDecimal("100.0", rounded.humidityPercent());
        assertEquals(600, rounded.sunDurationSeconds());

        observation.set(weatherObservation("2026-01-02T10:10:00Z", null, null, null, null,
                data("1500.0"), data("0.0"), data("0.0")));
        WeatherSuggestionResponse boundaries = client.suggest(48.0, 16.0, takeoff);
        assertTrue(boundaries.available());
        assertDecimal("1500.0", boundaries.airPressureHpa());
        assertDecimal("0.0", boundaries.humidityPercent());
        assertEquals(0, boundaries.sunDurationSeconds());

        observation.set(weatherObservation("2026-01-02T10:10:00Z", null, null, null, null,
                data("1500.05"), data("100.05"), data("600.5")));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(weatherObservation("2026-01-02T10:10:00Z", null, null, null, null,
                data("-0.06"), data("-0.05"), data("-0.5")));
        assertUnavailable(client.suggest(48.0, 16.0, takeoff));

        observation.set(weatherObservation("2026-01-02T10:10:00Z", data("10.0"), null, null, null,
                data("1500.05"), data("100.05"), data("600.5")));
        WeatherSuggestionResponse outOfRange = client.suggest(48.0, 16.0, takeoff);
        assertTrue(outOfRange.available());
        assertDecimal("10.0", outOfRange.temperatureCelsius());
        assertNull(outOfRange.airPressureHpa());
        assertNull(outOfRange.humidityPercent());
        assertNull(outOfRange.sunDurationSeconds());
    }

    @Test
    void backfillLookupReportsRateLimitWithoutRetryAndSuggestionStaysUnavailable() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicInteger observationCalls = new AtomicInteger();
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return StubResponse.json(200, stations);
            }
            if (path.equals(OBSERVATION_PATH)) {
                observationCalls.incrementAndGet();
                return StubResponse.json(429, "{\"error\":\"rate limited\"}");
            }
            return StubResponse.json(404, "{}");
        });
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        WeatherLookupResult result = client.suggestForBackfill(48.0, 16.0, takeoff);
        assertTrue(result.rateLimited());
        assertUnavailable(result.suggestion());
        assertEquals(1, observationCalls.get(), "the backfill lookup must not retry a rate limit");

        WeatherSuggestionResponse suggestion = client.suggest(48.0, 16.0, takeoff);
        assertUnavailable(suggestion);
        assertEquals(2, observationCalls.get(), "the suggestion endpoint must not retry a rate limit");
        assertEquals(3, stub.requests().size(), "one station list and two observation requests");
    }

    @Test
    void backfillRateLimitFromStationListIsReportedAndNotCached() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(429, "{\"error\":\"rate limited\"}")
                : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        WeatherLookupResult first = client.suggestForBackfill(48.0, 16.0, takeoff);
        assertTrue(first.rateLimited());
        assertUnavailable(first.suggestion());
        WeatherSuggestionResponse suggestion = client.suggest(48.0, 16.0, takeoff);
        assertUnavailable(suggestion);
        WeatherLookupResult second = client.suggestForBackfill(48.0, 16.0, takeoff);
        assertTrue(second.rateLimited());
        assertEquals(3, stationRequestCount(stub), "a failed station load is not cached");
    }

    @Test
    void backfillProviderRequestsRespectConfiguredIntervalIncludingStationList() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"),
                data("10.0"), data("1.5"));
        List<Long> requestStarts = new CopyOnWriteArrayList<>();
        List<Long> sleeps = new CopyOnWriteArrayList<>();
        StubServer stub = server((path, query) -> {
            requestStarts.add(clock.millis());
            return path.equals(STATION_PATH)
                    ? StubResponse.json(200, stations)
                    : path.equals(OBSERVATION_PATH)
                            ? StubResponse.json(200, observation)
                            : StubResponse.json(404, "{}");
        });
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock, 200L,
                () -> {
                    sleeps.add(200L);
                    clock.advance(200);
                });
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");
        long base = clock.millis();

        assertTrue(client.suggestForBackfill(48.0, 16.0, takeoff).suggestion().available());
        assertTrue(client.suggestForBackfill(48.0, 16.0, takeoff).suggestion().available());

        assertEquals(List.of(base, base + 200L, base + 400L), requestStarts,
                "station list and observations start at the configured interval");
        assertEquals(List.of(200L, 200L), sleeps);
        assertEquals(1, stationRequestCount(stub));
        assertEquals(2, observationRequestCount(stub));
    }

    @Test
    void roundsAndNormalizesWindDirection() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(observationResponse(
                "2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("359.5"), data("1.5")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        assertEquals(0, client.suggest(48.0, 16.0, takeoff).windDirectionDegrees());
        observation.set(observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("180.5"), data("1.5")));
        assertEquals(181, client.suggest(48.0, 16.0, takeoff).windDirectionDegrees());
        observation.set(observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("-0.5"), data("1.5")));
        assertEquals(359, client.suggest(48.0, 16.0, takeoff).windDirectionDegrees());
        observation.set(observationResponse("2026-01-02T10:10:00Z", data("10.0"), data("1.0"), data("720.0"), data("1.5")));
        assertEquals(0, client.suggest(48.0, 16.0, takeoff).windDirectionDegrees());
    }

    @Test
    void currentUsesSixHourLookbackTruncatedEndAndNewestAtOrBeforeNow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = currentObservation(
                new String[] {"2026-01-02T10:30:00+00:00", "2026-01-02T10:20:00+00:00",
                        "2026-01-02T10:10:00+00:00"},
                dataValues("30.0", "20.0", "10.0"), dataValues("1.0", "2.0", "3.0"),
                dataValues("90.0", "180.0", "270.0"), dataValues("1.5", "2.5", "3.5"),
                dataValues("1000.0", "1010.0", "1020.0"), dataValues("50.0", "60.0", "70.0"),
                dataValues("100", "200", "300"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant now = Instant.parse("2026-01-02T10:25:30Z");

        WeatherSuggestionResponse response = client.current(48.0, 16.0, now);

        assertTrue(response.available());
        assertEquals("Station One", response.stationName());
        assertEquals("2026-01-02T10:20:00+00:00", response.observedAt());
        assertDecimal("20.0", response.temperatureCelsius());
        assertDecimal("7.2", response.windSpeedKmh());
        assertDecimal("9.0", response.windGustKmh());
        assertEquals(180, response.windDirectionDegrees());
        assertDecimal("1010.0", response.airPressureHpa());
        assertDecimal("60.0", response.humidityPercent());
        assertEquals(200, response.sunDurationSeconds());
        assertEquals(2, stub.requests().size());
        RecordedRequest observationRequest = stub.requests().get(1);
        assertEquals("GET", observationRequest.method());
        assertEquals(OBSERVATION_PATH, observationRequest.path());
        assertEquals("parameters=tl,ff,dd,ffx,p,rf,so&start=2026-01-02T04:20&end=2026-01-02T10:20"
                + "&station_ids=station-1", observationRequest.query());
        for (RecordedRequest request : stub.requests()) {
            assertTrue(request.host().startsWith("127.0.0.1:"), "no live network request");
        }
    }

    @Test
    void currentAppliesConversionsRoundingAndBounds() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        AtomicReference<String> observation = new AtomicReference<>(currentObservation(
                new String[] {"2026-01-02T10:20:00+00:00"},
                dataValues("12.25"), dataValues("1.125"), dataValues("359.6"), dataValues("2.5"),
                dataValues("1500.06"), dataValues("100.06"), dataValues("600.6")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        WeatherSuggestionResponse outOfRange = client.current(48.0, 16.0, now);
        assertTrue(outOfRange.available());
        assertDecimal("12.3", outOfRange.temperatureCelsius());
        assertDecimal("4.1", outOfRange.windSpeedKmh());
        assertDecimal("9.0", outOfRange.windGustKmh());
        assertEquals(0, outOfRange.windDirectionDegrees());
        assertNull(outOfRange.airPressureHpa(), "rounded pressure above 1500 is null");
        assertNull(outOfRange.humidityPercent(), "rounded humidity above 100 is null");
        assertNull(outOfRange.sunDurationSeconds(), "rounded sun duration above 600 is null");

        observation.set(currentObservation(new String[] {"2026-01-02T10:20:00+00:00"},
                dataValues("12.35"), dataValues("0.0"), dataValues("-0.5"), dataValues("0.0"),
                dataValues("1500.04"), dataValues("100.04"), dataValues("600.4")));
        WeatherSuggestionResponse bounded = client.current(48.0, 16.0, now);
        assertDecimal("12.4", bounded.temperatureCelsius());
        assertEquals(359, bounded.windDirectionDegrees());
        assertDecimal("1500.0", bounded.airPressureHpa());
        assertDecimal("100.0", bounded.humidityPercent());
        assertEquals(600, bounded.sunDurationSeconds());
    }

    @Test
    void currentHandlesNullElementsAndAbsentDataIndices() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        AtomicReference<String> observation = new AtomicReference<>(currentObservation(
                new String[] {"2026-01-02T10:20:00+00:00"},
                dataValues("null"), dataValues("1.5"), dataValues("null"), dataValues("2.5"),
                dataValues("null"), dataValues("55.0"), dataValues("null")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        WeatherSuggestionResponse partial = client.current(48.0, 16.0, now);
        assertTrue(partial.available());
        assertNull(partial.temperatureCelsius());
        assertDecimal("5.4", partial.windSpeedKmh());
        assertDecimal("9.0", partial.windGustKmh());
        assertNull(partial.windDirectionDegrees());
        assertNull(partial.airPressureHpa());
        assertDecimal("55.0", partial.humidityPercent());
        assertNull(partial.sunDurationSeconds());

        observation.set(currentObservation(
                new String[] {"2026-01-02T10:30:00+00:00", "2026-01-02T10:20:00+00:00"},
                dataValues("12.0"), dataValues("1.0"), dataValues("90.0"), dataValues("1.5"),
                dataValues("1013.0"), dataValues("55.0"), dataValues("100")));
        assertUnavailable(client.current(48.0, 16.0, now));
    }

    @Test
    void acceptsProviderTimestampsWithoutSeconds() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(
                weatherObservation("2026-01-02T10:10+00:00", data("12.25"), data("1.125"), data("359.6"),
                        data("2.5"), data("1013.25"), data("55.55"), data("123.5")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);

        WeatherSuggestionResponse suggestion = client.suggest(48.0, 16.0,
                Instant.parse("2026-01-02T10:15:00Z"));
        assertTrue(suggestion.available());
        assertEquals("2026-01-02T10:10+00:00", suggestion.observedAt());
        assertDecimal("12.3", suggestion.temperatureCelsius());

        observation.set(weatherObservation("2026-01-02T10:30+00:00", data("12.25"), data("1.125"),
                data("359.6"), data("2.5"), data("1013.25"), data("55.55"), data("123.5")));
        WeatherSuggestionResponse current = client.current(48.0, 16.0,
                Instant.parse("2026-01-02T10:35:00Z"));
        assertTrue(current.available());
        assertEquals("2026-01-02T10:30+00:00", current.observedAt());
    }

    @Test
    void currentReturnsUnavailableOnProviderFailuresAndMalformedData() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        String timestamp = "2026-01-02T10:20:00+00:00";
        List<String> malformedBodies = List.of(
                "not-json",
                "{\"timestamps\":\"nope\",\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[123],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[\"not-a-timestamp\"],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[]}",
                "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":[]}}]}",
                "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"tl\":{\"data\":5}}}}]}",
                "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"tl\":{\"data\":[\"12\"]}}}}]}");
        AtomicReference<StubResponse> provider = new AtomicReference<>(new StubResponse(500, "{}", 0));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? provider.get()
                        : StubResponse.json(404, "{}"));
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 200, clock);

        for (int index = 0; index < malformedBodies.size() + 4; index++) {
            provider.set(index == 0 ? new StubResponse(500, "{\"error\":\"unavailable\"}", 0)
                    : index == 1 ? new StubResponse(429, "{\"error\":\"rate limited\"}", 0)
                    : index == 2 ? new StubResponse(200, "{\"timestamps\":[\"" + timestamp
                            + "\"],\"features\":[{\"properties\":{\"parameters\":{}}}]}", 600)
                    : index == 3 ? new StubResponse(200, malformedBodies.get(0), 0)
                    : new StubResponse(200, malformedBodies.get(index - 4), 0));
            assertUnavailable(client.current(48.0, 16.0, now));
        }
        GeosphereWeatherClient closedPort = new GeosphereWeatherClient("http://127.0.0.1:1/v1", 200, clock);
        assertUnavailable(closedPort.current(48.0, 16.0, now));
    }

    @Test
    void currentUsesOneStationListRequestPerHourAndDoesNotCacheFailedLoad() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = currentObservation(new String[] {"2026-01-02T10:20:00+00:00"},
                dataValues("12.0"), dataValues("1.0"), dataValues("90.0"), dataValues("1.5"),
                dataValues("1013.0"), dataValues("55.0"), dataValues("100"));
        AtomicReference<Boolean> healthy = new AtomicReference<>(false);
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return healthy.get() ? StubResponse.json(200, stations)
                        : StubResponse.json(500, "{\"error\":\"unavailable\"}");
            }
            return path.equals(OBSERVATION_PATH) ? StubResponse.json(200, observation)
                    : StubResponse.json(404, "{}");
        });
        GeosphereWeatherClient client = new GeosphereWeatherClient(stub.baseUrl(), 5000, clock);
        Instant now = Instant.parse("2026-01-02T10:25:30Z");

        assertUnavailable(client.current(48.0, 16.0, now));
        assertEquals(1, stationRequestCount(stub), "a failed station load is not cached");
        healthy.set(true);
        assertTrue(client.current(48.0, 16.0, now).available());
        assertEquals(2, stationRequestCount(stub), "a failed station load is retried");
        assertTrue(client.current(48.0, 16.0, now).available());
        assertEquals(2, stationRequestCount(stub), "a successful station list is cached for one hour");
        assertEquals(2, observationRequestCount(stub), "each current lookup requests one observation");
    }

    private static String currentObservation(String[] timestamps, String temperature, String windSpeed,
            String windDirection, String windGust, String pressure, String humidity, String sunDuration) {
        StringBuilder parameters = new StringBuilder();
        appendParameter(parameters, "tl", temperature);
        appendParameter(parameters, "ff", windSpeed);
        appendParameter(parameters, "dd", windDirection);
        appendParameter(parameters, "ffx", windGust);
        appendParameter(parameters, "p", pressure);
        appendParameter(parameters, "rf", humidity);
        appendParameter(parameters, "so", sunDuration);
        List<String> quoted = new java.util.ArrayList<>();
        for (String timestamp : timestamps) {
            quoted.add("\"" + timestamp + "\"");
        }
        return "{\"timestamps\":[" + String.join(",", quoted) + "],\"features\":[{\"properties\":"
                + "{\"parameters\":{" + parameters + "}}}]}";
    }

    private static String dataValues(String... values) {
        return "{\"data\":[" + String.join(",", values) + "]}";
    }

    private StubServer server(Responder responder) {
        StubServer server = new StubServer(responder);
        servers.add(server);
        return server;
    }

    private static int stationRequestCount(StubServer stub) {
        return (int) stub.requests().stream().filter(request -> request.path().equals(STATION_PATH)).count();
    }

    private static int observationRequestCount(StubServer stub) {
        return (int) stub.requests().stream().filter(request -> request.path().equals(OBSERVATION_PATH)).count();
    }

    private static void assertUnavailable(WeatherSuggestionResponse response) {
        assertFalse(response.available());
        assertNull(response.stationName());
        assertNull(response.observedAt());
        assertNull(response.temperatureCelsius());
        assertNull(response.windSpeedKmh());
        assertNull(response.windGustKmh());
        assertNull(response.windDirectionDegrees());
        assertNull(response.airPressureHpa());
        assertNull(response.humidityPercent());
        assertNull(response.sunDurationSeconds());
    }

    private static void assertNoTawesRequests(StubServer stub) {
        for (RecordedRequest request : stub.requests()) {
            String target = (request.path() + "?" + request.query()).toLowerCase(java.util.Locale.ROOT);
            assertFalse(target.contains("tawes"), "The client must not request a TAWES URL: " + target);
        }
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual.toPlainString());
    }

    private static String station(String id, String name, double latitude, double longitude) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"lat\":" + latitude
                + ",\"lon\":" + longitude + "}";
    }

    private static String stationWithSubStations(String id, String name, double latitude, double longitude,
            String subStations) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"lat\":" + latitude
                + ",\"lon\":" + longitude + ",\"sub_stations\":[" + subStations + "]}";
    }

    private static String stationResponse(String... stations) {
        return "{\"matching_stations\":[" + String.join(",", stations) + "]}";
    }

    private static String observationResponse(String timestamp, String temperature, String windSpeed,
            String windDirection, String windGust) {
        return observationResponse(timestamp, temperature, windSpeed, windDirection, windGust, null, null, null);
    }

    private static String weatherObservation(String timestamp, String temperature, String windSpeed,
            String windDirection, String windGust, String pressure, String humidity, String sunDuration) {
        return observationResponse(timestamp, temperature, windSpeed, windDirection, windGust, pressure, humidity,
                sunDuration);
    }

    private static String observationResponse(String timestamp, String temperature, String windSpeed,
            String windDirection, String windGust, String pressure, String humidity, String sunDuration) {
        StringBuilder parameters = new StringBuilder();
        appendParameter(parameters, "tl", temperature);
        appendParameter(parameters, "ff", windSpeed);
        appendParameter(parameters, "dd", windDirection);
        appendParameter(parameters, "ffx", windGust);
        appendParameter(parameters, "p", pressure);
        appendParameter(parameters, "rf", humidity);
        appendParameter(parameters, "so", sunDuration);
        appendQualityFlags(parameters);
        return "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":{\"parameters\":{"
                + parameters + "}}}]}";
    }

    private static void appendQualityFlags(StringBuilder parameters) {
        if (parameters.length() > 0) {
            parameters.append(',');
        }
        parameters.append("\"tl_flag\":{\"data\":[1]},\"p_flag\":{\"data\":[0]},")
                .append("\"rf_flag\":{\"data\":[\"unusable\"]},\"so_flag\":{\"data\":[1]}");
    }

    private static void appendParameter(StringBuilder parameters, String name, String value) {
        if (value == null) {
            return;
        }
        if (parameters.length() > 0) {
            parameters.append(',');
        }
        parameters.append('"').append(name).append("\":").append(value);
    }

    private static String data(String value) {
        return "{\"data\":[" + value + "]}";
    }

    private static final class MutableClock extends Clock {
        private volatile Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant value) {
            instant = value;
        }

        void advance(long millis) {
            instant = instant.plusMillis(millis);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private record RecordedRequest(String method, String path, String query, String host) {
    }

    private record StubResponse(int status, String body, long delayMillis) {
        static StubResponse json(int status, String body) {
            return new StubResponse(status, body, 0);
        }
    }

    @FunctionalInterface
    private interface Responder {
        StubResponse respond(String path, String query);
    }

    private static final class StubServer {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();

        private StubServer(Responder responder) {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
            server.createContext("/", exchange -> handle(exchange, responder));
            server.setExecutor(executor);
            server.start();
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        }

        List<RecordedRequest> requests() {
            return List.copyOf(requests);
        }

        private void handle(HttpExchange exchange, Responder responder) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            requests.add(new RecordedRequest(exchange.getRequestMethod(), path, query,
                    exchange.getRequestHeaders().getFirst("Host")));
            StubResponse response = responder.respond(path, query);
            if (response.delayMillis() > 0) {
                try {
                    Thread.sleep(response.delayMillis());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    exchange.close();
                    return;
                }
            }
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(response.status(), body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }

        void stop() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
