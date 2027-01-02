package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.weather.SynopWeatherClient;
import com.flightlog.backend.weather.SynopWeatherSuggestion;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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

class SynopWeatherClientTest {
    private static final String STATION_PATH = "/v1/station/historical/synop-v1-1h/filter";
    private static final String OBSERVATION_PATH = "/v1/station/historical/synop-v1-1h";
    private static final String OBSERVATION_QUERY_PREFIX =
            "parameters=N,ww,VV&start=2026-01-02T10:00&end=2026-01-02T10:00&station_ids=";
    private static final String OBSERVED_AT = "2026-01-02T10:00:00+00:00";
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final List<StubServer> servers = new CopyOnWriteArrayList<>();

    @AfterEach
    void stopServers() {
        servers.forEach(StubServer::stop);
        servers.clear();
    }

    @Test
    void usesExactStationAndObservationUrlsAndReturnsCategorySource() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, synopObservation(OBSERVED_AT, data("4"), null, null))
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        Instant takeoff = Instant.parse("2026-01-02T11:19:59+01:00");
        SynopWeatherSuggestion suggestion = client.suggest(48.0, 16.0, takeoff);

        assertEquals(WeatherCategory.CLOUDY, suggestion.weatherCategory());
        assertEquals("Station One", suggestion.stationName());
        assertEquals(OBSERVED_AT, suggestion.observedAt());
        assertEquals(2, stub.requests().size());
        RecordedRequest stationRequest = stub.requests().get(0);
        assertEquals("GET", stationRequest.method());
        assertEquals(STATION_PATH, stationRequest.path());
        assertEquals("is_active=true", stationRequest.query());
        assertNoApiKey(stationRequest);
        RecordedRequest observationRequest = stub.requests().get(1);
        assertEquals("GET", observationRequest.method());
        assertEquals(OBSERVATION_PATH, observationRequest.path());
        assertEquals(OBSERVATION_QUERY_PREFIX + "station-1", observationRequest.query());
        assertNoApiKey(observationRequest);
        assertNoLiveNetwork(stub);
    }

    @Test
    void truncatesTakeoffToUtcHourBoundary() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> expectedTimestamp = new AtomicReference<>("2026-01-02T10:00:00Z");
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return StubResponse.json(200, stations);
            }
            if (path.equals(OBSERVATION_PATH)) {
                return StubResponse.json(200, synopObservation(expectedTimestamp.get(), data("4"), null, null));
            }
            return StubResponse.json(404, "{}");
        });
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        SynopWeatherSuggestion atBoundary = client.suggest(48.0, 16.0, Instant.parse("2026-01-02T10:59:59Z"));
        assertEquals("parameters=N,ww,VV&start=2026-01-02T10:00&end=2026-01-02T10:00"
                + "&station_ids=station-1", stub.requests().get(1).query());
        assertEquals(WeatherCategory.CLOUDY, atBoundary.weatherCategory());
        expectedTimestamp.set("2026-01-02T11:00:00Z");
        SynopWeatherSuggestion nextHour = client.suggest(48.0, 16.0, Instant.parse("2026-01-02T11:00:00Z"));
        assertEquals("parameters=N,ww,VV&start=2026-01-02T11:00&end=2026-01-02T11:00"
                + "&station_ids=station-1", stub.requests().get(2).query());
        assertEquals(WeatherCategory.CLOUDY, nextHour.weatherCategory());
    }

    @Test
    void selectsNearestTopLevelStationAndIgnoresNestedSubStations() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String nested = station("nested", "Nested Station", 0.0, 0.0);
        double fartherLongitude = Math.toDegrees(40.0 / EARTH_RADIUS_KM);
        double closerLongitude = Math.toDegrees(20.0 / EARTH_RADIUS_KM);
        String stations = stationResponse(
                stationWithSubStations("top-far", "Top Far Station", 0.0, fartherLongitude, nested),
                stationWithSubStations("top-near", "Top Near Station", 0.0, closerLongitude, nested));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, synopObservation(OBSERVED_AT, data("4"), null, null))
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        SynopWeatherSuggestion suggestion = client.suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));

        assertEquals("Top Near Station", suggestion.stationName());
        assertEquals("parameters=N,ww,VV&start=2026-01-02T10:00&end=2026-01-02T10:00"
                + "&station_ids=top-near", stub.requests().get(1).query());
    }

    @Test
    void acceptsInclusiveFiftyKilometerBoundaryAndRejectsJustBeyond() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        double boundaryLongitude = Math.toDegrees(50.0 / EARTH_RADIUS_KM);
        double beyondLongitude = Math.toDegrees(50.00001 / EARTH_RADIUS_KM);
        String boundaryStations = stationResponse(station("boundary", "Boundary Station", 0.0, boundaryLongitude));
        String beyondStations = stationResponse(station("beyond", "Beyond Station", 0.0, beyondLongitude));
        AtomicReference<Boolean> useBoundary = new AtomicReference<>(true);
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, useBoundary.get() ? boundaryStations : beyondStations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, synopObservation(OBSERVED_AT, data("4"), null, null))
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient boundaryClient = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        SynopWeatherSuggestion boundary = boundaryClient
                .suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z"));
        assertEquals(WeatherCategory.CLOUDY, boundary.weatherCategory());
        assertEquals("Boundary Station", boundary.stationName());

        useBoundary.set(false);
        SynopWeatherClient beyondClient = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        assertNoSuggestion(beyondClient.suggest(0.0, 0.0, Instant.parse("2026-01-02T10:15:00Z")));
        assertEquals(1, observationRequestCount(stub), "a station beyond 50 km sends no observation request");
    }

    @Test
    void cachesSuccessfulStationListForOneHour() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, synopObservation(OBSERVED_AT, data("4"), null, null))
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");
        client.suggest(48.0, 16.0, takeoff);
        client.suggest(48.0, 16.0, takeoff);
        assertEquals(1, stationRequestCount(stub));
        clock.set(Instant.parse("2026-01-02T10:59:59Z"));
        client.suggest(48.0, 16.0, takeoff);
        assertEquals(1, stationRequestCount(stub));
        clock.set(Instant.parse("2026-01-02T11:00:01Z"));
        client.suggest(48.0, 16.0, takeoff);
        assertEquals(2, stationRequestCount(stub));
    }

    @Test
    void doesNotCacheFailedStationLoadAndDoesNotRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicInteger stationCalls = new AtomicInteger();
        StubServer stub = server((path, query) -> {
            if (path.equals(STATION_PATH)) {
                return stationCalls.incrementAndGet() == 1
                        ? StubResponse.json(500, "{\"error\":\"unavailable\"}")
                        : StubResponse.json(200, stations);
            }
            if (path.equals(OBSERVATION_PATH)) {
                return StubResponse.json(200, synopObservation(OBSERVED_AT, data("4"), null, null));
            }
            return StubResponse.json(404, "{}");
        });
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(1, stationRequestCount(stub));
        assertEquals(WeatherCategory.CLOUDY, client.suggest(48.0, 16.0, takeoff).weatherCategory());
        assertEquals(2, stationRequestCount(stub), "a failed station load is not cached");
    }

    @Test
    void returnsNoCategoryForNonSuccessAndMalformedProviderResponsesWithoutRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<StubResponse> observation = new AtomicReference<>(StubResponse.json(500, "{}"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? observation.get()
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(1, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "not-json"));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(2, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "{\"timestamps\":[]}"));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(3, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "{\"timestamps\":[\"" + OBSERVED_AT + "\"],"
                + "\"features\":[]}"));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(4, observationRequestCount(stub));
        observation.set(StubResponse.json(200, "{\"timestamps\":[\"" + OBSERVED_AT + "\"],"
                + "\"features\":[{\"properties\":{\"parameters\":\"broken\"}}]}"));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(5, observationRequestCount(stub));
        observation.set(StubResponse.json(200, synopObservation("2026-01-02T11:00:00+00:00", data("4"), null,
                null)));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        assertEquals(6, observationRequestCount(stub));
        assertEquals(1, stationRequestCount(stub), "the station list cache is reused");

        StubServer malformedStationsStub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, "not-json")
                : StubResponse.json(404, "{}"));
        SynopWeatherClient malformedClient = new SynopWeatherClient(malformedStationsStub.baseUrl(), 5000,
                clock);
        assertNoSuggestion(malformedClient.suggest(48.0, 16.0, takeoff));
        assertEquals(1, stationRequestCount(malformedStationsStub));
    }

    @Test
    void boundsRequestsWithFiveSecondTimeoutAndDoesNotRetry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? new StubResponse(200, synopObservation(OBSERVED_AT, data("4"), null, null), 8000)
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        long started = System.nanoTime();

        SynopWeatherSuggestion suggestion = client.suggest(48.0, 16.0, Instant.parse("2026-01-02T10:15:00Z"));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
        assertNoSuggestion(suggestion);
        assertEquals(1, observationRequestCount(stub));
        assertTrue(elapsed.toMillis() >= 4500,
                "The request timeout fired before the configured 5 seconds: " + elapsed);
        assertTrue(elapsed.toMillis() < 7500,
                "The request timeout did not bound the request near 5 seconds: " + elapsed);
    }

    @Test
    void mapsPresentWeatherFogCodes() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(
                synopObservation(OBSERVED_AT, data("5"), data("40"), null));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        for (int code = 40; code <= 49; code++) {
            observation.set(synopObservation(OBSERVED_AT, data("5"), data(String.valueOf(code)), null));
            SynopWeatherSuggestion suggestion = client.suggest(48.0, 16.0, takeoff);
            assertEquals(WeatherCategory.FOG, suggestion.weatherCategory(), "ww " + code);
            assertEquals("Station One", suggestion.stationName(), "ww " + code);
            assertEquals(OBSERVED_AT, suggestion.observedAt(), "ww " + code);
        }
        observation.set(synopObservation(OBSERVED_AT, data("5"), data("39"), null));
        assertEquals(WeatherCategory.CLOUDY, client.suggest(48.0, 16.0, takeoff).weatherCategory());
        observation.set(synopObservation(OBSERVED_AT, data("9"), data("50"), null));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
    }

    @Test
    void mapsVisibilityFogCodesOnlyWhenPresentWeatherIsMissing() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(
                synopObservation(OBSERVED_AT, null, null, data("0")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        for (int code = 0; code <= 9; code++) {
            observation.set(synopObservation(OBSERVED_AT, null, null, data(String.valueOf(code))));
            SynopWeatherSuggestion suggestion = client.suggest(48.0, 16.0, takeoff);
            assertEquals(WeatherCategory.FOG, suggestion.weatherCategory(), "VV " + code);
            assertEquals("Station One", suggestion.stationName(), "VV " + code);
            assertEquals(OBSERVED_AT, suggestion.observedAt(), "VV " + code);
        }
        observation.set(synopObservation(OBSERVED_AT, null, null, data("10")));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        observation.set(synopObservation(OBSERVED_AT, data("2"), data("60"), data("5")));
        SynopWeatherSuggestion nonFogWeather = client.suggest(48.0, 16.0, takeoff);
        assertEquals(WeatherCategory.SUNNY, nonFogWeather.weatherCategory(),
                "a non-fog ww with low VV must not give FOG");
        observation.set(synopObservation(OBSERVED_AT, null, data("60"), data("5")));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
    }

    @Test
    void mapsCloudCoverRangesAndReturnsSourceFieldsOnlyWithCategory() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(
                synopObservation(OBSERVED_AT, data("0"), null, null));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        for (int cloudCover = 0; cloudCover <= 2; cloudCover++) {
            observation.set(synopObservation(OBSERVED_AT, data(String.valueOf(cloudCover)), null, null));
            assertEquals(WeatherCategory.SUNNY,
                    client.suggest(48.0, 16.0, takeoff).weatherCategory(), "N " + cloudCover);
        }
        for (int cloudCover = 3; cloudCover <= 6; cloudCover++) {
            observation.set(synopObservation(OBSERVED_AT, data(String.valueOf(cloudCover)), null, null));
            assertEquals(WeatherCategory.CLOUDY,
                    client.suggest(48.0, 16.0, takeoff).weatherCategory(), "N " + cloudCover);
        }
        for (int cloudCover = 7; cloudCover <= 8; cloudCover++) {
            observation.set(synopObservation(OBSERVED_AT, data(String.valueOf(cloudCover)), null, null));
            assertEquals(WeatherCategory.VERY_CLOUDY,
                    client.suggest(48.0, 16.0, takeoff).weatherCategory(), "N " + cloudCover);
        }
        observation.set(synopObservation(OBSERVED_AT, data("9"), null, null));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
    }

    @Test
    void treatsMissingNullNonNumericFractionalAndOutOfRangeCodesAsMissing() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        AtomicReference<String> observation = new AtomicReference<>(
                synopObservation(OBSERVED_AT, null, null, null));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant takeoff = Instant.parse("2026-01-02T10:15:00Z");

        List<String> invalidCloudCoverValues = List.of(
                "{\"data\":[null]}", "{\"data\":[]}", "{\"data\":[4.5]}", "{\"data\":[\"4\"]}",
                "{\"data\":[10]}", "{\"data\":[-1]}");
        for (String cloudCover : invalidCloudCoverValues) {
            observation.set(synopObservation(OBSERVED_AT, cloudCover, null, null));
            assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
        }
        observation.set(synopObservation(OBSERVED_AT, "{\"data\":[4]}", "{\"data\":[4.5]}",
                "{\"data\":[5]}"));
        assertEquals(WeatherCategory.FOG, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "a fractional ww is treated as missing so low VV gives FOG");
        observation.set(synopObservation(OBSERVED_AT, data("4"), data("45"), "{\"data\":[100]}"));
        assertEquals(WeatherCategory.FOG, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "an out-of-range VV does not change a present weather fog code");
        observation.set(synopObservation(OBSERVED_AT, data("0"), data("45.5"), null));
        assertEquals(WeatherCategory.SUNNY, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "a fractional ww is treated as missing");
        observation.set(synopObservation(OBSERVED_AT, data("0"), data("\"45\""), null));
        assertEquals(WeatherCategory.SUNNY, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "a non-numeric ww is treated as missing");
        observation.set(synopObservation(OBSERVED_AT, data("0"), data("45"), "{\"data\":[100]}"));
        assertEquals(WeatherCategory.FOG, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "a valid fog ww wins over an out-of-range VV");
        observation.set(synopObservation(OBSERVED_AT, "{\"data\":[4]}", null, "{\"data\":[5.5]}"));
        assertEquals(WeatherCategory.CLOUDY, client.suggest(48.0, 16.0, takeoff).weatherCategory(),
                "a fractional VV is treated as missing");
        observation.set(synopObservation(OBSERVED_AT, null, null, "{\"data\":[9.5]}"));
        assertNoSuggestion(client.suggest(48.0, 16.0, takeoff));
    }

    @Test
    void acceptsProviderTimestampsWithoutSecondsAndWholeNumberFloatCodes() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observedAt = "2026-01-02T10:00+00:00";
        AtomicReference<String> observation = new AtomicReference<>(
                synopObservation(observedAt, data("4.0"), data("null"), data("80.0")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        SynopWeatherSuggestion suggestion = client.suggest(48.0, 16.0,
                Instant.parse("2026-01-02T10:15:00Z"));
        assertEquals(WeatherCategory.CLOUDY, suggestion.weatherCategory());
        assertEquals("Station One", suggestion.stationName());
        assertEquals(observedAt, suggestion.observedAt());

        SynopWeatherSuggestion current = client.current(48.0, 16.0,
                Instant.parse("2026-01-02T10:25:30Z"));
        assertEquals(WeatherCategory.CLOUDY, current.weatherCategory());
        assertEquals(observedAt, current.observedAt());

        observation.set(synopObservation(observedAt, data("4.0"), data("45.0"), data("null")));
        assertEquals(WeatherCategory.FOG, client.suggest(48.0, 16.0,
                Instant.parse("2026-01-02T10:15:00Z")).weatherCategory(),
                "a whole-number float ww code is a valid fog code");
    }

    @Test
    void currentUsesSixHourLookbackTruncatedEndAndNewestAtOrBeforeNow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        String observation = currentObservation(
                new String[] {"2026-01-02T11:00:00+00:00", "2026-01-02T10:00:00+00:00",
                        "2026-01-02T09:00:00+00:00"},
                dataValues("1", "4", "8"), dataValues("null", "null", "null"),
                dataValues("null", "null", "null"));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation)
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);
        Instant now = Instant.parse("2026-01-02T10:25:30Z");

        SynopWeatherSuggestion suggestion = client.current(48.0, 16.0, now);

        assertEquals(WeatherCategory.CLOUDY, suggestion.weatherCategory());
        assertEquals("Station One", suggestion.stationName());
        assertEquals("2026-01-02T10:00:00+00:00", suggestion.observedAt());
        assertEquals(2, stub.requests().size());
        RecordedRequest observationRequest = stub.requests().get(1);
        assertEquals("GET", observationRequest.method());
        assertEquals(OBSERVATION_PATH, observationRequest.path());
        assertEquals("parameters=N,ww,VV&start=2026-01-02T04:00&end=2026-01-02T10:00"
                + "&station_ids=station-1", observationRequest.query());
        for (RecordedRequest request : stub.requests()) {
            assertNoApiKey(request);
            assertTrue(request.host().startsWith("127.0.0.1:"), "no live network request");
        }
    }

    @Test
    void currentAppliesSynopCodesAndFogPrecedence() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        AtomicReference<String> observation = new AtomicReference<>();
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("8"), dataValues("40"),
                dataValues("null")));
        assertEquals(WeatherCategory.FOG, client.current(48.0, 16.0, now).weatherCategory());
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("1"), dataValues("39"),
                dataValues("null")));
        assertEquals(WeatherCategory.SUNNY, client.current(48.0, 16.0, now).weatherCategory());
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("8"), dataValues("null"),
                dataValues("9")));
        assertEquals(WeatherCategory.FOG, client.current(48.0, 16.0, now).weatherCategory());
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("7"), dataValues("null"),
                dataValues("10")));
        assertEquals(WeatherCategory.VERY_CLOUDY, client.current(48.0, 16.0, now).weatherCategory());
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("9"), dataValues("null"),
                dataValues("null")));
        assertNoSuggestion(client.current(48.0, 16.0, now));
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("10"), dataValues("null"),
                dataValues("null")));
        assertNoSuggestion(client.current(48.0, 16.0, now));
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("4.5"), dataValues("null"),
                dataValues("null")));
        assertNoSuggestion(client.current(48.0, 16.0, now));
        observation.set(currentObservation(new String[] {OBSERVED_AT}, dataValues("3"), dataValues("100"),
                dataValues("null")));
        assertEquals(WeatherCategory.CLOUDY, client.current(48.0, 16.0, now).weatherCategory());
    }

    @Test
    void currentHandlesNullElementsAndAbsentDataIndices() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        AtomicReference<String> observation = new AtomicReference<>(currentObservation(
                new String[] {"2026-01-02T10:00:00+00:00"}, dataValues("null"), dataValues("null"),
                dataValues("null")));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? StubResponse.json(200, observation.get())
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 5000, clock);

        assertNoSuggestion(client.current(48.0, 16.0, now));

        observation.set(currentObservation(
                new String[] {"2026-01-02T10:30:00+00:00", "2026-01-02T10:00:00+00:00"},
                dataValues("2"), dataValues("null"), dataValues("null")));
        assertNoSuggestion(client.current(48.0, 16.0, now));
    }

    @Test
    void currentReturnsNoSuggestionOnProviderFailuresAndMalformedData() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-02T10:00:00Z"));
        String stations = stationResponse(station("station-1", "Station One", 48.0, 16.0));
        Instant now = Instant.parse("2026-01-02T10:25:30Z");
        List<String> malformedBodies = List.of(
                "not-json",
                "{\"timestamps\":\"nope\",\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[123],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[\"not-a-timestamp\"],\"features\":[{\"properties\":{\"parameters\":{}}}]}",
                "{\"timestamps\":[\"" + OBSERVED_AT + "\"],\"features\":[]}",
                "{\"timestamps\":[\"" + OBSERVED_AT + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":[]}}]}",
                "{\"timestamps\":[\"" + OBSERVED_AT + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"N\":{\"data\":5}}}}]}",
                "{\"timestamps\":[\"" + OBSERVED_AT + "\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"N\":{\"data\":[\"4\"]}}}}]}");
        AtomicReference<StubResponse> provider = new AtomicReference<>(new StubResponse(500, "{}", 0));
        StubServer stub = server((path, query) -> path.equals(STATION_PATH)
                ? StubResponse.json(200, stations)
                : path.equals(OBSERVATION_PATH)
                        ? provider.get()
                        : StubResponse.json(404, "{}"));
        SynopWeatherClient client = new SynopWeatherClient(stub.baseUrl(), 200, clock);

        for (int index = 0; index < malformedBodies.size() + 4; index++) {
            provider.set(index == 0 ? new StubResponse(500, "{\"error\":\"unavailable\"}", 0)
                    : index == 1 ? new StubResponse(429, "{\"error\":\"rate limited\"}", 0)
                    : index == 2 ? new StubResponse(200, "{\"timestamps\":[\"" + OBSERVED_AT
                            + "\"],\"features\":[{\"properties\":{\"parameters\":{}}}]}", 600)
                    : index == 3 ? new StubResponse(200, malformedBodies.get(0), 0)
                    : new StubResponse(200, malformedBodies.get(index - 4), 0));
            assertNoSuggestion(client.current(48.0, 16.0, now));
        }
        SynopWeatherClient closedPort = new SynopWeatherClient("http://127.0.0.1:1/v1", 200, clock);
        assertNoSuggestion(closedPort.current(48.0, 16.0, now));
    }

    private static String currentObservation(String[] timestamps, String cloudCover, String presentWeather,
            String visibility) {
        StringBuilder parameters = new StringBuilder();
        appendParameter(parameters, "N", cloudCover);
        appendParameter(parameters, "ww", presentWeather);
        appendParameter(parameters, "VV", visibility);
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

    private static void assertNoSuggestion(SynopWeatherSuggestion suggestion) {
        assertNull(suggestion.weatherCategory());
        assertNull(suggestion.stationName());
        assertNull(suggestion.observedAt());
    }

    private static void assertNoApiKey(RecordedRequest request) {
        String query = request.query() == null ? "" : request.query().toLowerCase(java.util.Locale.ROOT);
        assertFalse(query.contains("apikey") || query.contains("api_key") || query.contains("key="),
                "The client must not send an API key: " + query);
    }

    private static void assertNoLiveNetwork(StubServer stub) {
        assertTrue(stub.requests().size() > 0);
        for (RecordedRequest request : stub.requests()) {
            assertNotNull(request.host());
            assertTrue(request.host().startsWith("127.0.0.1:"),
                    "The client must call only the local stub: " + request.host());
        }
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

    private static String synopObservation(String timestamp, String cloudCover, String presentWeather,
            String visibility) {
        StringBuilder parameters = new StringBuilder();
        appendParameter(parameters, "N", cloudCover);
        appendParameter(parameters, "ww", presentWeather);
        appendParameter(parameters, "VV", visibility);
        return "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":{\"parameters\":{"
                + parameters + "}}}]}";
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
