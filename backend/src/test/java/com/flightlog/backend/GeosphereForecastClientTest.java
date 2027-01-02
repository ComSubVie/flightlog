package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.weather.AirfieldForecastEntryResponse;
import com.flightlog.backend.weather.GeosphereForecastClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GeosphereForecastClientTest {
    private static final String FORECAST_PATH = "/v1/timeseries/forecast/nwp-v2-1h-1km";
    private static final Instant NOW = Instant.parse("2026-01-02T10:30:00Z");
    private static final String VALID_QUERY = "parameters=2t,10u,10v,10fg,tcc,tp&lat_lon=47.25,15.5"
            + "&start=2026-01-02T11:00&end=2026-01-02T23:00";

    private final List<StubServer> servers = new CopyOnWriteArrayList<>();

    @AfterEach
    void stopServers() {
        servers.forEach(StubServer::stop);
        servers.clear();
    }

    @Test
    void usesExactForecastUrlWithParametersCoordinatesAndHourBounds() {
        String body = forecastBody(new String[] {"2026-01-02T11:00:00Z"}, "2t", valueData("10.0"));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);

        assertEquals(1, entries.size());
        assertEquals(1, stub.requests().size());
        RecordedRequest request = stub.requests().get(0);
        assertEquals("GET", request.method());
        assertEquals(FORECAST_PATH, request.path());
        assertEquals(VALID_QUERY, request.query());
        assertTrue(request.host().startsWith("127.0.0.1:"), "no live network request");
        assertFalse(request.query().contains("2r"));
        assertFalse(request.query().contains("msl"));
        assertFalse(request.query().contains("sund"));
        assertFalse(request.query().contains(",sy"));

        client.forecast(47.0, 15.0, Instant.parse("2026-01-02T10:00:00Z"));
        assertEquals("parameters=2t,10u,10v,10fg,tcc,tp&lat_lon=47.0,15.0"
                + "&start=2026-01-02T11:00&end=2026-01-02T23:00", stub.requests().get(1).query());
    }

    @Test
    void derivesExactFieldValuesRoundingAndWindDirection() {
        String body = forecastBody(
                new String[] {"2026-01-02T10:00:00Z", "2026-01-02T11:00:00Z", "2026-01-02T12:00:00Z",
                        "2026-01-02T13:00:00Z"},
                "2t", valueData("99", "12.25", "12.35", "0"),
                "10u", valueData("9", "3.0", "0", "0"),
                "10v", valueData("9", "4.0", "-1.0", "0"),
                "10fg", valueData("9", "2.5", "1.25", "0"),
                "tcc", valueData("9", "31.25", "75", "81.25"),
                "tp", valueData("9", "0.04", "-0.5", "0.5"));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);

        assertEquals(3, entries.size());
        AirfieldForecastEntryResponse first = entries.get(0);
        assertEquals("2026-01-02T11:00:00Z", first.forecastAt());
        assertDecimal("12.3", first.temperatureCelsius());
        assertDecimal("18.0", first.windSpeedKmh());
        assertDecimal("9.0", first.windGustKmh());
        assertEquals(217, first.windDirectionDegrees());
        assertEquals(WeatherCategory.CLOUDY, first.weatherCategory());
        assertDecimal("0.0", first.precipitationMm());

        AirfieldForecastEntryResponse second = entries.get(1);
        assertEquals("2026-01-02T12:00:00Z", second.forecastAt());
        assertDecimal("12.4", second.temperatureCelsius());
        assertDecimal("3.6", second.windSpeedKmh());
        assertDecimal("4.5", second.windGustKmh());
        assertEquals(0, second.windDirectionDegrees());
        assertEquals(WeatherCategory.CLOUDY, second.weatherCategory());
        assertNull(second.precipitationMm());

        AirfieldForecastEntryResponse third = entries.get(2);
        assertEquals("2026-01-02T13:00:00Z", third.forecastAt());
        assertDecimal("0.0", third.temperatureCelsius());
        assertDecimal("0.0", third.windSpeedKmh());
        assertDecimal("0.0", third.windGustKmh());
        assertNull(third.windDirectionDegrees(), "both wind components zero yields null direction");
        assertEquals(WeatherCategory.VERY_CLOUDY, third.weatherCategory());
        assertDecimal("0.5", third.precipitationMm());
        for (AirfieldForecastEntryResponse entry : entries) {
            assertFalse(entry.weatherCategory() == WeatherCategory.FOG, "FOG is never derived");
        }
    }

    @Test
    void mapsCloudEightBoundariesAndOutOfRangeTccToNull() {
        String body = forecastBody(
                new String[] {"2026-01-02T11:00:00Z", "2026-01-02T12:00:00Z", "2026-01-02T13:00:00Z",
                        "2026-01-02T14:00:00Z", "2026-01-02T15:00:00Z", "2026-01-02T16:00:00Z"},
                "2t", valueData("1", "1", "1", "1", "1", "1"),
                "tcc", valueData("0", "31.25", "75", "81.25", "93.75", "100"));
        String outOfRange = forecastBody(
                new String[] {"2026-01-02T11:00:00Z", "2026-01-02T12:00:00Z", "2026-01-02T13:00:00Z"},
                "2t", valueData("1", "1", "1"),
                "tcc", valueData("null", "100.1", "-0.1"));
        AtomicReference<String> current = new AtomicReference<>(body);
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, current.get())
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> boundaries = client.forecast(47.25, 15.5, NOW);
        assertEquals(List.of(WeatherCategory.SUNNY, WeatherCategory.CLOUDY, WeatherCategory.CLOUDY,
                WeatherCategory.VERY_CLOUDY, WeatherCategory.VERY_CLOUDY, WeatherCategory.VERY_CLOUDY),
                boundaries.stream().map(AirfieldForecastEntryResponse::weatherCategory).toList());

        current.set(outOfRange);
        List<AirfieldForecastEntryResponse> invalid = client.forecast(47.25, 15.5, NOW);
        assertEquals(3, invalid.size());
        for (AirfieldForecastEntryResponse entry : invalid) {
            assertNull(entry.weatherCategory(), "out-of-range tcc yields a null category");
        }

        String missingTcc = forecastBody(new String[] {"2026-01-02T11:00:00Z"}, "2t", valueData("1"));
        current.set(missingTcc);
        List<AirfieldForecastEntryResponse> missing = client.forecast(47.25, 15.5, NOW);
        assertEquals(1, missing.size());
        assertNull(missing.get(0).weatherCategory());
    }

    @Test
    void limitsTwelveEntriesInAscendingOrderAndOmitsAllNullEntries() {
        List<String> timestamps = new ArrayList<>();
        List<String> temperatures = new ArrayList<>();
        for (int hour = 0; hour < 14; hour++) {
            timestamps.add(Instant.parse("2026-01-02T11:00:00Z").plusSeconds(hour * 3600L).toString());
            temperatures.add(String.valueOf(hour + 1));
        }
        List<String> shuffled = new ArrayList<>();
        List<String> shuffledTemperatures = new ArrayList<>();
        for (int index = 13; index >= 0; index--) {
            shuffled.add(timestamps.get(index));
            shuffledTemperatures.add(temperatures.get(index));
        }
        String body = forecastBody(shuffled.toArray(new String[0]),
                "2t", valueData(shuffledTemperatures.toArray(new String[0])));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);

        assertEquals(12, entries.size());
        assertEquals("2026-01-02T11:00:00Z", entries.get(0).forecastAt());
        assertEquals("2026-01-02T22:00:00Z", entries.get(11).forecastAt());
        for (int index = 1; index < entries.size(); index++) {
            assertTrue(Instant.parse(entries.get(index - 1).forecastAt())
                    .isBefore(Instant.parse(entries.get(index).forecastAt())), "ascending order");
        }

        String withNullEntry = forecastBody(
                new String[] {"2026-01-02T11:00:00Z", "2026-01-02T12:00:00Z", "2026-01-02T13:00:00Z"},
                "2t", valueData("1", "null", "3"),
                "10u", valueData("1", "null", "1"),
                "10v", valueData("1", "null", "1"),
                "10fg", valueData("1", "null", "1"),
                "tcc", valueData("10", "null", "10"),
                "tp", valueData("0.1", "null", "0.3"));
        stub.responder = (path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, withNullEntry)
                : StubResponse.json(404, "{}");
        List<AirfieldForecastEntryResponse> omitted = client.forecast(47.25, 15.5, NOW);
        assertEquals(List.of("2026-01-02T11:00:00Z", "2026-01-02T13:00:00Z"),
                omitted.stream().map(AirfieldForecastEntryResponse::forecastAt).toList());
    }

    @Test
    void absentIndexAndNullElementYieldOnlyNullValues() {
        String body = forecastBody(
                new String[] {"2026-01-02T11:00:00Z", "2026-01-02T12:00:00Z"},
                "2t", valueData("5.5"),
                "10u", valueData("null", "null"),
                "10v", valueData("null", "null"),
                "10fg", valueData("1.5"),
                "tcc", valueData("10", "null"),
                "tp", valueData("0.2"));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);

        assertEquals(1, entries.size());
        AirfieldForecastEntryResponse entry = entries.get(0);
        assertEquals("2026-01-02T11:00:00Z", entry.forecastAt());
        assertDecimal("5.5", entry.temperatureCelsius());
        assertNull(entry.windSpeedKmh());
        assertDecimal("5.4", entry.windGustKmh());
        assertNull(entry.windDirectionDegrees());
        assertEquals(WeatherCategory.SUNNY, entry.weatherCategory());
        assertDecimal("0.2", entry.precipitationMm());
    }

    @Test
    void acceptsProviderTimestampsWithoutSeconds() {
        String body = forecastBody(new String[] {"2026-01-02T11:00+00:00", "2026-01-02T12:00+00:00"},
                "2t", valueData("12.25", "13.0"));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);

        assertEquals(2, entries.size());
        assertEquals("2026-01-02T11:00+00:00", entries.get(0).forecastAt());
        assertDecimal("12.3", entries.get(0).temperatureCelsius());
        assertEquals("2026-01-02T12:00+00:00", entries.get(1).forecastAt());
    }

    @Test
    void returnsEmptyListOnFailuresMalformedResponsesAndTimeout() {
        List<StubResponse> failures = List.of(
                new StubResponse(500, "{\"error\":\"unavailable\"}", 0),
                new StubResponse(429, "{\"error\":\"rate limited\"}", 0),
                new StubResponse(200, "not-json", 0),
                new StubResponse(200, "{\"timestamps\":\"no\",\"features\":[]}", 0),
                new StubResponse(200, "{\"timestamps\":[],\"features\":[]}", 0),
                new StubResponse(200, "{\"timestamps\":[123],\"features\":[]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"not-a-timestamp\"],\"features\":[]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"2026-01-02T11:00:00Z\"],\"features\":[]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"2026-01-02T11:00:00Z\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":[]}}]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"2026-01-02T11:00:00Z\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"2t\":{\"data\":5}}}}]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"2026-01-02T11:00:00Z\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{\"2t\":{\"data\":[\"x\"]}}}}]}", 0),
                new StubResponse(200, "{\"timestamps\":[\"2026-01-02T11:00:00Z\"],\"features\":[{\"properties\":"
                        + "{\"parameters\":{}}}]}", 600));
        AtomicReference<StubResponse> current = new AtomicReference<>(failures.get(0));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? current.get()
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 200);

        for (StubResponse failure : failures) {
            current.set(failure);
            List<AirfieldForecastEntryResponse> entries = client.forecast(47.25, 15.5, NOW);
            assertNotNull(entries, "forecast is never null");
            assertTrue(entries.isEmpty(), "expected an empty forecast: " + failure);
        }

        GeosphereForecastClient closedPort = new GeosphereForecastClient("http://127.0.0.1:1/v1", 200);
        assertTrue(closedPort.forecast(47.25, 15.5, NOW).isEmpty());
    }

    @Test
    void makesOneRequestPerCallWithoutCachingAndOnlyCallsForecastPath() {
        String body = forecastBody(new String[] {"2026-01-02T11:00:00Z"}, "2t", valueData("4.0"));
        StubServer stub = server((path, query) -> path.equals(FORECAST_PATH)
                ? StubResponse.json(200, body)
                : StubResponse.json(404, "{}"));
        GeosphereForecastClient client = new GeosphereForecastClient(stub.baseUrl(), 5000);

        client.forecast(47.25, 15.5, NOW);
        client.forecast(47.25, 15.5, NOW);

        assertEquals(2, stub.requests().size());
        for (RecordedRequest request : stub.requests()) {
            assertEquals(FORECAST_PATH, request.path());
            assertTrue(request.host().startsWith("127.0.0.1:"));
        }
    }

    private StubServer server(Responder responder) {
        StubServer server = new StubServer(responder);
        servers.add(server);
        return server;
    }

    private static String forecastBody(String[] timestamps, String... parameterParts) {
        StringBuilder parameters = new StringBuilder();
        for (int index = 0; index + 1 < parameterParts.length; index += 2) {
            if (parameters.length() > 0) {
                parameters.append(',');
            }
            parameters.append('"').append(parameterParts[index]).append("\":").append(parameterParts[index + 1]);
        }
        List<String> quoted = new ArrayList<>();
        for (String timestamp : timestamps) {
            quoted.add("\"" + timestamp + "\"");
        }
        return "{\"timestamps\":[" + String.join(",", quoted) + "],\"features\":[{\"properties\":"
                + "{\"parameters\":{" + parameters + "}}}]}";
    }

    private static String valueData(String... values) {
        return "{\"data\":[" + String.join(",", values) + "]}";
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual.toPlainString());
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
        private volatile Responder responder;

        private StubServer(Responder responder) {
            this.responder = responder;
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
            server.createContext("/", this::handle);
            server.setExecutor(executor);
            server.start();
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        }

        List<RecordedRequest> requests() {
            return List.copyOf(requests);
        }

        private void handle(HttpExchange exchange) throws IOException {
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
