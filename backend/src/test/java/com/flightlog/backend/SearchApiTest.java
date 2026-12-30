package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-global-search;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String OPERATION_DESCRIPTION = "Returns grouped readable pilots, models, airfields, "
            + "flights, and batteries matching the trimmed case-insensitive query, with at most 10 results per group "
            + "and no pagination. Airfields the caller cannot read are excluded, and flight results never reveal "
            + "hidden airfield identity. All authenticated roles can read it, and the read writes no row or audit "
            + "entry.";
    private static final String QUERY_DESCRIPTION = "Trimmed search text used for this response.";
    private static final String PILOTS_DESCRIPTION = "Up to 10 readable pilot matches ordered by name "
            + "case-insensitive ascending, then ID ascending; empty when none match.";
    private static final String MODELS_DESCRIPTION = "Up to 10 readable model matches ordered by name "
            + "case-insensitive ascending, then ID ascending; empty when none match.";
    private static final String AIRFIELDS_DESCRIPTION = "Up to 10 readable airfield matches ordered by name "
            + "case-insensitive ascending, then ID ascending; empty when none match.";
    private static final String FLIGHTS_DESCRIPTION = "Up to 10 visible flight matches ordered by takeoff time "
            + "descending, then ID ascending; empty when none match. Hidden airfield names never match or appear.";
    private static final String BATTERIES_DESCRIPTION = "Up to 10 readable battery matches ordered by name "
            + "case-insensitive ascending, then ID ascending; empty when none match.";
    private static final String RESULT_ID_DESCRIPTION = "Numeric record identifier for the result link.";
    private static final String RESULT_LABEL_DESCRIPTION = "Primary display label for this result.";
    private static final String RESULT_CONTEXT_DESCRIPTION = "Secondary display context for this result, or an "
            + "empty string when none applies.";
    private static final Set<String> RESPONSE_PROPERTIES = Set.of("query", "pilots", "models", "airfields",
            "flights", "batteries");
    private static final Set<String> RESULT_PROPERTIES = Set.of("id", "label", "context");
    private static final Set<String> ERROR_PROPERTIES = Set.of("timestamp", "status", "error", "message",
            "fieldErrors");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private long managedPilotId;
    private long otherPilotId;
    private long publicVisibilityFieldId;
    private long ownerVisibilityFieldId;
    private long sharedVisibilityFieldId;
    private long hiddenPrivateFieldId;
    private long hiddenFlightId;
    private long namePilotId;
    private long descriptionPilotId;
    private long registrationPilotId;
    private long modelNameId;
    private long airfieldNameId;
    private long airfieldMadbId;
    private long batteryNameId;
    private long eventFlightId;
    private long pilotNameFlightId;
    private long modelNameFlightId;
    private long airfieldNameFlightId;
    private long batteryNameFlightId;
    private long multiBatteryFlightId;
    private long multiBatteryAlphaBatteryId;
    private long multiBatteryBetaBatteryId;
    private long fallbackFlightId;
    private long parityPilotId;
    private long parityModelId;
    private long parityAirfieldId;
    private long parityBatteryId;
    private long parityFlightId;
    private long tiePilotFirstId;
    private long tiePilotSecondId;
    private long tieModelFirstId;
    private long tieModelSecondId;
    private long tieAirfieldFirstId;
    private long tieAirfieldSecondId;
    private long tieBatteryFirstId;
    private long tieBatterySecondId;
    private long tieFlightFirstId;
    private long tieFlightSecondId;
    private final long[] capPilotIds = new long[11];
    private final long[] capModelIds = new long[11];
    private final long[] capAirfieldIds = new long[11];
    private final long[] capBatteryIds = new long[11];
    private final long[] capFlightIds = new long[11];
    private final String[] capPilotNames = new String[11];
    private final String[] capModelNames = new String[11];
    private final String[] capAirfieldNames = new String[11];
    private final String[] capBatteryNames = new String[11];
    private final String[] capFlightEvents = new String[11];

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = login("test-admin", PASSWORD);
        Account pilotAccount = createAccount("global-search-pilot");
        Account viewerAccount = createAccount("global-search-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);

        managedPilotId = createPilot("Managed Profile Pilot", "Managed profile description", "D-MGD1");
        otherPilotId = createPilot("Other Profile Pilot", "Other profile description", "D-OTH1");
        addManager(adminToken, managedPilotId, pilotAccount.userId());

        publicVisibilityFieldId = createAirfield("Visibility Public Park", null, "PUBLIC", null, 47.1, 11.1);
        ownerVisibilityFieldId = createAirfield("Visibility Owner Meadow", null, "PRIVATE", managedPilotId,
                47.2, 11.2);
        sharedVisibilityFieldId = createAirfield("Visibility Shared Glade", null, "PRIVATE", otherPilotId,
                47.3, 11.3);
        shareAirfield(adminToken, sharedVisibilityFieldId, managedPilotId);
        hiddenPrivateFieldId = createAirfield("Hidden Citadel", null, "PRIVATE", otherPilotId, 47.4, 11.4);

        namePilotId = createPilot("Ambername Pilot", "Plain pilot description", "D-AMBER");
        descriptionPilotId = createPilot("Plaindesc Pilot", "Amberdesc pilot note", null);
        registrationPilotId = createPilot("Plainreg Pilot", "Plain registration description", "D-AMBERREG");
        long zetaContextPilotId = createPilot("Zeta Context Pilot", "Context pilot", null);
        long alphaContextPilotId = createPilot("alpha Context Pilot", "Context pilot", null);
        modelNameId = createModel(zetaContextPilotId, "Ambermodel Aircraft");
        addPilotToModel(modelNameId, alphaContextPilotId);
        airfieldNameId = createAirfield("Amberfield Strip", null, "PUBLIC", null, 47.61, 15.62);
        airfieldMadbId = createAirfield("Plain Madb Strip", "AT7788", "PUBLIC", null, 47.62, 15.63);
        long betaBatteryPilotId = createPilot("Beta Battery Pilot", "Battery context", null);
        long alphaBatteryPilotId = createPilot("alpha Battery Pilot", "Battery context", null);
        batteryNameId = createBattery(betaBatteryPilotId, "Amberpack Battery");
        addPilotToBattery(batteryNameId, alphaBatteryPilotId);

        long flightPilotId = createPilot("Shared Flight Pilot", "Flight context", null);
        long flightModelId = createModel(flightPilotId, "Shared Aircraft Model");
        long flightAirfieldId = createAirfield("Shared Public Field", null, "PUBLIC", null, 47.7, 11.5);
        long flightBatteryId = createBattery(flightPilotId, "Shared Pack");
        long pilotNameFlightPilotId = createPilot("Flightpilotmarker Pilot", "Flight pilot marker", null);
        addPilotToModel(flightModelId, pilotNameFlightPilotId);
        pilotNameFlightId = createFlight(pilotNameFlightPilotId, flightModelId, flightAirfieldId, List.of(),
                "Plain event", "Plain weather", "2031-01-01T10:00:00Z", 60);
        eventFlightId = createFlight(flightPilotId, flightModelId, flightAirfieldId, List.of(flightBatteryId),
                "Eventonlymarker sortie", "Weatheronlymarker skies", "2032-01-01T10:00:00Z", 60);
        long modelNameFlightModelId = createModel(flightPilotId, "Flightmodelmarker Model");
        modelNameFlightId = createFlight(flightPilotId, modelNameFlightModelId, flightAirfieldId,
                List.of(flightBatteryId), "Plain model event", "Plain weather", "2033-01-01T10:00:00Z", 60);
        long airfieldNameFlightAirfieldId = createAirfield("Flightairfieldmarker Strip", null, "PUBLIC", null,
                47.8, 11.6);
        airfieldNameFlightId = createFlight(flightPilotId, flightModelId, airfieldNameFlightAirfieldId,
                List.of(flightBatteryId), "Plain airfield event", "Plain weather", "2034-01-01T10:00:00Z", 60);
        long batteryNameFlightBatteryId = createBattery(flightPilotId, "Flightbatterymarker Pack");
        batteryNameFlightId = createFlight(flightPilotId, flightModelId, flightAirfieldId,
                List.of(batteryNameFlightBatteryId), "Plain battery event", "Plain weather",
                "2035-01-01T10:00:00Z", 60);
        multiBatteryAlphaBatteryId = createBattery(flightPilotId, "Multibatteryalpha Pack");
        multiBatteryBetaBatteryId = createBattery(flightPilotId, "Multibatterybeta Pack");
        multiBatteryFlightId = createFlight(flightPilotId, flightModelId, flightAirfieldId,
                List.of(multiBatteryAlphaBatteryId, multiBatteryBetaBatteryId), "Multi battery event",
                "Plain weather", "2035-06-01T10:00:00Z", 60);
        long hiddenModelId = createModel(otherPilotId, "Hidden Flight Model");
        hiddenFlightId = createFlight(otherPilotId, hiddenModelId, hiddenPrivateFieldId, List.of(),
                "Hiddenfieldflight", "Clear", "2036-01-01T10:00:00Z", 60);
        fallbackFlightId = createFlight(flightPilotId, flightModelId, flightAirfieldId, List.of(flightBatteryId),
                null, "Fallbacktoken clear", "2037-01-01T10:00:00Z", 60);

        parityPilotId = createPilot("Roleparity Pilot", "Role parity description", null);
        parityModelId = createModel(parityPilotId, "Roleparity Model");
        parityAirfieldId = createAirfield("Roleparity Public Field", null, "PUBLIC", null, 48.1, 12.2);
        parityBatteryId = createBattery(parityPilotId, "Roleparity Pack");
        parityFlightId = createFlight(parityPilotId, parityModelId, parityAirfieldId, List.of(parityBatteryId),
                "Roleparity Flight", "Roleparity Weather", "2038-01-01T10:00:00Z", 120);

        long tieResourcePilotId = createPilot("Tie Resource Pilot", "Tie resource", null);
        tiePilotFirstId = createPilot("Tiepilotsame Pilot", "Tie pilot", null);
        tiePilotSecondId = createPilot("Tiepilotsame Pilot", "Tie pilot", null);
        tieModelFirstId = createModel(tieResourcePilotId, "Tiemodelsame Model");
        tieModelSecondId = createModel(tieResourcePilotId, "Tiemodelsame Model");
        tieAirfieldFirstId = createAirfield("Tieairfieldsame Field", null, "PUBLIC", null, 49.1, 13.1);
        tieAirfieldSecondId = createAirfield("Tieairfieldsame Field", null, "PUBLIC", null, 49.1, 13.1);
        tieBatteryFirstId = createBattery(tieResourcePilotId, "Tiebatterysame Pack");
        tieBatterySecondId = createBattery(tieResourcePilotId, "Tiebatterysame Pack");
        long tieFlightModelFirstId = createModel(tieResourcePilotId, "Tie Flight Model One");
        long tieFlightModelSecondId = createModel(tieResourcePilotId, "Tie Flight Model Two");
        tieFlightFirstId = createFlight(tieResourcePilotId, tieFlightModelFirstId, tieAirfieldFirstId, List.of(),
                "Tieflightsame Sortie", "Plain weather", "2041-01-01T10:00:00Z", 60);
        tieFlightSecondId = createFlight(tieResourcePilotId, tieFlightModelSecondId, tieAirfieldFirstId, List.of(),
                "Tieflightsame Sortie", "Plain weather", "2041-01-01T10:00:00Z", 60);

        for (int index = 0; index < capPilotIds.length; index++) {
            String suffix = String.format("%02d", index + 1);
            capPilotNames[index] = "Capmark Pilot " + suffix;
            capPilotIds[index] = createPilot(capPilotNames[index], "Cap pilot " + suffix, "D-CAP" + suffix);
        }
        for (int index = 0; index < capModelIds.length; index++) {
            String suffix = String.format("%02d", index + 1);
            capModelNames[index] = "Capmark Model " + suffix;
            capModelIds[index] = createModel(capPilotIds[0], capModelNames[index]);
        }
        for (int index = 0; index < capAirfieldIds.length; index++) {
            String suffix = String.format("%02d", index + 1);
            capAirfieldNames[index] = "Capmark Field " + suffix;
            capAirfieldIds[index] = createAirfield(capAirfieldNames[index], null, "PUBLIC", null,
                    50.1 + index * 0.01, 14.1 + index * 0.01);
        }
        for (int index = 0; index < capBatteryIds.length; index++) {
            String suffix = String.format("%02d", index + 1);
            capBatteryNames[index] = "Capmark Pack " + suffix;
            capBatteryIds[index] = createBattery(capPilotIds[0], capBatteryNames[index]);
        }
        long capFlightModelId = createModel(capPilotIds[0], "Capflight Model");
        long capFlightAirfieldId = createAirfield("Capflight Airfield", null, "PUBLIC", null, 51.1, 15.1);
        Instant base = Instant.parse("2030-01-01T00:00:00Z");
        for (int index = 0; index < capFlightIds.length; index++) {
            String suffix = String.format("%02d", index + 1);
            capFlightEvents[index] = "Capmark Flight " + suffix;
            capFlightIds[index] = createFlight(capPilotIds[0], capFlightModelId, capFlightAirfieldId, List.of(),
                    capFlightEvents[index], "Clear", base.plusSeconds((index + 1L) * 3600L).toString(), 60);
        }
    }

    @Test
    void globalSearchApiMatchesFieldsTrimsOrdersCapsAndKeepsRoleParity() throws Exception {
        var state = snapshotState();
        assertFieldMatches();
        assertExactRoleParityResponse();
        assertGroupCapsAndOrdering();
        assertTieBreakers();
        assertHiddenAirfieldNeverMatchesOrAppears();
        assertAirfieldVisibilityByRole();
        assertEquals(state, snapshotState(), "global search writes no row or audit entry");
    }

    private void assertFieldMatches() throws Exception {
        JsonNode pilotName = search(adminToken, "  aMbErNaMe  ");
        assertEquals("aMbErNaMe", pilotName.path("query").asText(), "trimmed query echo keeps input case");
        assertResult(pilotName.path("pilots"), 0, namePilotId, "Ambername Pilot", "D-AMBER");
        assertEmptyGroups(pilotName, "models", "airfields", "flights", "batteries");

        JsonNode description = search(adminToken, "amberdesc");
        assertResult(description.path("pilots"), 0, descriptionPilotId, "Plaindesc Pilot", "");
        assertEmptyGroups(description, "models", "airfields", "flights", "batteries");

        JsonNode registration = search(adminToken, "amberreg");
        assertResult(registration.path("pilots"), 0, registrationPilotId, "Plainreg Pilot", "D-AMBERREG");

        JsonNode model = search(adminToken, "ambermodel");
        assertResult(model.path("models"), 0, modelNameId, "Ambermodel Aircraft",
                "alpha Context Pilot, Zeta Context Pilot");

        JsonNode airfieldName = search(adminToken, "amberfield");
        assertResult(airfieldName.path("airfields"), 0, airfieldNameId, "Amberfield Strip", "47.61, 15.62");

        JsonNode airfieldMadb = search(adminToken, "at7788");
        assertResult(airfieldMadb.path("airfields"), 0, airfieldMadbId, "Plain Madb Strip", "47.62, 15.63");

        JsonNode battery = search(adminToken, "amberpack");
        assertResult(battery.path("batteries"), 0, batteryNameId, "Amberpack Battery",
                "alpha Battery Pilot, Beta Battery Pilot · ACTIVE");

        JsonNode event = search(adminToken, "eventonlymarker");
        assertResult(event.path("flights"), 0, eventFlightId, "Shared Flight Pilot · Shared Aircraft Model",
                "Eventonlymarker sortie");
        JsonNode weather = search(adminToken, "weatheronlymarker");
        assertResult(weather.path("flights"), 0, eventFlightId, "Shared Flight Pilot · Shared Aircraft Model",
                "Eventonlymarker sortie");
        JsonNode flightPilot = search(adminToken, "flightpilotmarker");
        assertResult(flightPilot.path("flights"), 0, pilotNameFlightId,
                "Flightpilotmarker Pilot · Shared Aircraft Model", "Plain event");
        assertTrue(containsId(flightPilot.path("pilots"),
                findPilotIdByName(adminToken, "Flightpilotmarker Pilot")), "flight pilot marker pilot result");
        JsonNode flightModel = search(adminToken, "flightmodelmarker");
        assertResult(flightModel.path("flights"), 0, modelNameFlightId,
                "Shared Flight Pilot · Flightmodelmarker Model", "Plain model event");
        assertTrue(containsId(flightModel.path("models"), findModelIdByName(adminToken, "Flightmodelmarker Model")),
                "flight model marker model result");
        JsonNode flightAirfield = search(adminToken, "flightairfieldmarker");
        assertResult(flightAirfield.path("flights"), 0, airfieldNameFlightId,
                "Shared Flight Pilot · Shared Aircraft Model", "Plain airfield event");
        assertTrue(containsId(flightAirfield.path("airfields"),
                findAirfieldIdByName(adminToken, "Flightairfieldmarker Strip")), "flight airfield marker airfield");
        JsonNode flightBattery = search(adminToken, "flightbatterymarker");
        assertResult(flightBattery.path("flights"), 0, batteryNameFlightId,
                "Shared Flight Pilot · Shared Aircraft Model", "Plain battery event");
        assertTrue(containsId(flightBattery.path("batteries"),
                findBatteryIdByName(adminToken, "Flightbatterymarker Pack")), "flight battery marker battery result");
        JsonNode multiBatteryAlpha = search(adminToken, "multibatteryalpha");
        assertResult(multiBatteryAlpha.path("flights"), 0, multiBatteryFlightId,
                "Shared Flight Pilot · Shared Aircraft Model", "Multi battery event");
        assertResult(multiBatteryAlpha.path("batteries"), 0, multiBatteryAlphaBatteryId,
                "Multibatteryalpha Pack", "Shared Flight Pilot · ACTIVE");
        JsonNode multiBatteryBeta = search(adminToken, "multibatterybeta");
        assertResult(multiBatteryBeta.path("flights"), 0, multiBatteryFlightId,
                "Shared Flight Pilot · Shared Aircraft Model", "Multi battery event");
        assertResult(multiBatteryBeta.path("batteries"), 0, multiBatteryBetaBatteryId,
                "Multibatterybeta Pack", "Shared Flight Pilot · ACTIVE");

        JsonNode fallback = search(adminToken, "fallbacktoken");
        assertResult(fallback.path("flights"), 0, fallbackFlightId, "Shared Flight Pilot · Shared Aircraft Model",
                "2037-01-01T10:00:00Z");

        JsonNode none = search(adminToken, "znomatchtoken");
        assertEquals(Set.of("query", "pilots", "models", "airfields", "flights", "batteries"),
                fieldNames(none), "search response properties");
        assertEmptyGroups(none, "pilots", "models", "airfields", "flights", "batteries");
    }

    private void assertExactRoleParityResponse() throws Exception {
        JsonNode admin = search(adminToken, "Roleparity");
        assertEquals(admin, search(pilotToken, "Roleparity"), "PILOT role parity for readable groups");
        assertEquals(admin, search(viewerToken, "Roleparity"), "VIEWER role parity for readable groups");
        assertResult(admin.path("pilots"), 0, parityPilotId, "Roleparity Pilot", "");
        assertResult(admin.path("models"), 0, parityModelId, "Roleparity Model", "Roleparity Pilot");
        assertResult(admin.path("airfields"), 0, parityAirfieldId, "Roleparity Public Field", "48.1, 12.2");
        assertResult(admin.path("flights"), 0, parityFlightId, "Roleparity Pilot · Roleparity Model",
                "Roleparity Flight");
        assertResult(admin.path("batteries"), 0, parityBatteryId, "Roleparity Pack", "Roleparity Pilot · ACTIVE");
    }

    private void assertGroupCapsAndOrdering() throws Exception {
        for (String token : List.of(adminToken, pilotToken, viewerToken)) {
            JsonNode response = search(token, "capmark");
            assertEquals(10, response.path("pilots").size(), "pilot group cap");
            assertEquals(10, response.path("models").size(), "model group cap");
            assertEquals(10, response.path("airfields").size(), "airfield group cap");
            assertEquals(10, response.path("flights").size(), "flight group cap");
            assertEquals(10, response.path("batteries").size(), "battery group cap");

            for (int index = 0; index < 10; index++) {
                assertEquals(capPilotIds[index], response.path("pilots").get(index).path("id").longValue(),
                        "pilot cap order " + index);
                assertEquals(capPilotNames[index], response.path("pilots").get(index).path("label").asText(),
                        "pilot cap label " + index);
                assertEquals(capModelIds[index], response.path("models").get(index).path("id").longValue(),
                        "model cap order " + index);
                assertEquals(capModelNames[index], response.path("models").get(index).path("label").asText(),
                        "model cap label " + index);
                assertEquals(capAirfieldIds[index], response.path("airfields").get(index).path("id").longValue(),
                        "airfield cap order " + index);
                assertEquals(capAirfieldNames[index], response.path("airfields").get(index).path("label").asText(),
                        "airfield cap label " + index);
                assertEquals(capBatteryIds[index], response.path("batteries").get(index).path("id").longValue(),
                        "battery cap order " + index);
                assertEquals(capBatteryNames[index], response.path("batteries").get(index).path("label").asText(),
                        "battery cap label " + index);
                int flightIndex = 10 - index;
                assertEquals(capFlightIds[flightIndex],
                        response.path("flights").get(index).path("id").longValue(),
                        "flight cap descending order " + index);
                assertEquals(capFlightEvents[flightIndex],
                        response.path("flights").get(index).path("context").asText(),
                        "flight cap context " + index);
            }
        }
    }

    private void assertTieBreakers() throws Exception {
        JsonNode pilotTie = search(adminToken, "tiepilot");
        assertIdOrder(pilotTie.path("pilots"), tiePilotFirstId, tiePilotSecondId, "pilot same-name tie");
        JsonNode modelTie = search(adminToken, "tiemodel");
        assertIdOrder(modelTie.path("models"), tieModelFirstId, tieModelSecondId, "model same-name tie");
        JsonNode airfieldTie = search(adminToken, "tieairfield");
        assertIdOrder(airfieldTie.path("airfields"), tieAirfieldFirstId, tieAirfieldSecondId,
                "airfield same-name tie");
        JsonNode batteryTie = search(adminToken, "tiebattery");
        assertIdOrder(batteryTie.path("batteries"), tieBatteryFirstId, tieBatterySecondId,
                "battery same-name tie");
        JsonNode flightTie = search(adminToken, "tieflight");
        assertIdOrder(flightTie.path("flights"), tieFlightFirstId, tieFlightSecondId,
                "flight same-takeoff tie");
    }

    private void assertHiddenAirfieldNeverMatchesOrAppears() throws Exception {
        JsonNode admin = search(adminToken, "hidden citadel");
        assertTrue(containsId(admin.path("airfields"), hiddenPrivateFieldId), "ADMIN hidden airfield match");
        assertEquals(hiddenFlightId, admin.path("flights").get(0).path("id").longValue(),
                "ADMIN flight matched through readable hidden airfield name");
        assertEquals("Hiddenfieldflight", admin.path("flights").get(0).path("context").asText(),
                "ADMIN flight context");

        for (String token : List.of(pilotToken, viewerToken)) {
            JsonNode hiddenName = search(token, "hidden citadel");
            assertEmptyGroups(hiddenName, "pilots", "models", "airfields", "flights", "batteries");
            assertFalse(hiddenName.toString().contains("Hidden Citadel"),
                    "hidden airfield name never appears in results");
            assertFalse(hiddenName.toString().contains(String.valueOf(hiddenPrivateFieldId)),
                    "hidden airfield identity never appears in results");

            JsonNode hiddenFlight = search(token, "hiddenfieldflight");
            assertResult(hiddenFlight.path("flights"), 0, hiddenFlightId,
                    "Other Profile Pilot · Hidden Flight Model", "Hiddenfieldflight");
            assertFalse(hiddenFlight.toString().contains("Hidden Citadel"),
                    "hidden airfield name never appears in flight results");
        }
    }

    private void assertAirfieldVisibilityByRole() throws Exception {
        JsonNode admin = search(adminToken, "visibility");
        assertIdOrder(admin.path("airfields"), ownerVisibilityFieldId, publicVisibilityFieldId,
                sharedVisibilityFieldId, "ADMIN airfield visibility");
        JsonNode pilot = search(pilotToken, "visibility");
        assertIdOrder(pilot.path("airfields"), ownerVisibilityFieldId, publicVisibilityFieldId,
                sharedVisibilityFieldId, "PILOT airfield visibility");
        JsonNode viewer = search(viewerToken, "visibility");
        assertEquals(1, viewer.path("airfields").size(), "VIEWER airfield visibility count");
        assertEquals(publicVisibilityFieldId, viewer.path("airfields").get(0).path("id").longValue(),
                "VIEWER sees only public airfield");
        assertEmptyGroups(search(pilotToken, "hidden citadel"), "airfields", "flights");
        assertEmptyGroups(search(viewerToken, "hidden citadel"), "airfields", "flights");
    }

    @Test
    void globalSearchApiValidatesQueryAuthenticationAndResponseErrors() throws Exception {
        for (Map<String, String> blank : List.of(Map.of("q", ""), Map.of("q", "   "), Map.of("q", "\t  "))) {
            var response = rawRequest(blank, adminToken);
            assertEquals(400, response.getStatus(), "blank q status " + blank);
            JsonNode error = tree(response.getContentAsString());
            assertErrorShape(error, "blank q");
            assertEquals("q must not be blank", error.path("message").asText(), "blank q message");
            assertTrue(error.path("fieldErrors").isObject() && error.path("fieldErrors").has("q"),
                    "blank q field error key");
            assertTrue(error.path("fieldErrors").path("q").isTextual()
                    && !error.path("fieldErrors").path("q").asText().isBlank(), "blank q field error detail");
        }

        var missing = mockMvc.perform(get("/api/search").header("Authorization", "Bearer " + adminToken))
                .andReturn().getResponse();
        missing.setCharacterEncoding("UTF-8");
        assertEquals(400, missing.getStatus(), "missing q status");
        JsonNode missingError = tree(missing.getContentAsString());
        assertErrorShape(missingError, "missing q");
        assertEquals("Request could not be parsed", missingError.path("message").asText(), "missing q message");
        assertEquals(0, missingError.path("fieldErrors").size(), "missing q field errors");

        mockMvc.perform(get("/api/search").param("q", "Dawn")).andExpect(status().isUnauthorized());
    }

    @Test
    void globalSearchApiOpenApiContractIsExact() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode root = tree(document);
        JsonNode operation = root.path("paths").path("/api/search").path("get");
        assertEquals(List.of("Search"), textList(operation.path("tags"), "tag"), "search tag");
        assertEquals("search", operation.path("operationId").asText(), "search operationId");
        assertEquals("Search readable records", operation.path("summary").asText(), "search summary");
        assertEquals(OPERATION_DESCRIPTION, operation.path("description").asText(), "search description");
        assertTrue(operation.path("security").isArray()
                && operation.path("security").toString().contains("bearerAuth"), "search bearer security");

        assertEquals(Set.of("200", "400", "401"), fieldNames(operation.path("responses")),
                "search response statuses");
        assertEquals("#/components/schemas/SearchResponse",
                operation.path("responses").path("200").path("content").path("application/json").path("schema")
                        .path("$ref").asText(), "search 200 schema");
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    operation.path("responses").path(status).path("content").path("application/json")
                            .path("schema").path("$ref").asText(), "search " + status + " schema");
        }
        assertFalse(operation.path("responses").has("403"), "search must not document 403");
        assertFalse(operation.path("responses").has("404"), "search must not document 404");
        assertFalse(operation.path("responses").has("409"), "search must not document 409");

        JsonNode parameters = operation.path("parameters");
        assertEquals(1, parameters.size(), "search parameter count");
        JsonNode q = parameters.path(0);
        assertEquals("q", q.path("name").asText(), "search parameter name");
        assertEquals("query", q.path("in").asText(), "search parameter location");
        assertTrue(q.path("required").isBoolean() && q.path("required").asBoolean(),
                "search parameter required true");
        assertTrue(q.path("description").isTextual() && !q.path("description").asText().isBlank(),
                "search parameter description nonblank");
        assertEquals("string", q.path("schema").path("type").asText(), "search parameter type");
        assertFalse(q.path("schema").has("format"), "search parameter no format");
        assertFalse(q.path("schema").has("enum"), "search parameter no enum");
        assertFalse(q.path("schema").has("allowableValues"), "search parameter no allowableValues");
        assertFalse(q.path("schema").has("pattern"), "search parameter no pattern");

        JsonNode schemas = root.path("components").path("schemas");
        assertSearchResponseSchema(schemas.path("SearchResponse"));
        assertSearchResultSchema(schemas.path("SearchResultResponse"));
    }

    private void assertSearchResponseSchema(JsonNode schema) throws Exception {
        assertTrue(schema.isObject(), "SearchResponse schema");
        assertEquals(RESPONSE_PROPERTIES, fieldNames(schema.path("properties")), "SearchResponse properties");
        assertEquals(RESPONSE_PROPERTIES, textSet(schema.path("required")), "SearchResponse required");
        JsonNode query = schema.path("properties").path("query");
        assertEquals("string", query.path("type").asText(), "SearchResponse.query type");
        assertEquals(QUERY_DESCRIPTION, query.path("description").asText(), "SearchResponse.query description");
        assertFalse(query.has("nullable"), "SearchResponse.query not nullable");
        assertFalse(query.has("anyOf"), "SearchResponse.query no anyOf");
        assertFalse(query.has("oneOf"), "SearchResponse.query no oneOf");
        assertArrayProperty(schema.path("properties").path("pilots"), PILOTS_DESCRIPTION);
        assertArrayProperty(schema.path("properties").path("models"), MODELS_DESCRIPTION);
        assertArrayProperty(schema.path("properties").path("airfields"), AIRFIELDS_DESCRIPTION);
        assertArrayProperty(schema.path("properties").path("flights"), FLIGHTS_DESCRIPTION);
        assertArrayProperty(schema.path("properties").path("batteries"), BATTERIES_DESCRIPTION);
    }

    private void assertSearchResultSchema(JsonNode schema) throws Exception {
        assertTrue(schema.isObject(), "SearchResultResponse schema");
        assertEquals(RESULT_PROPERTIES, fieldNames(schema.path("properties")), "SearchResultResponse properties");
        assertEquals(RESULT_PROPERTIES, textSet(schema.path("required")), "SearchResultResponse required");
        JsonNode id = schema.path("properties").path("id");
        assertEquals("integer", id.path("type").asText(), "SearchResultResponse.id type");
        assertEquals("int64", id.path("format").asText(), "SearchResultResponse.id format");
        assertEquals(RESULT_ID_DESCRIPTION, id.path("description").asText(), "SearchResultResponse.id description");
        assertFalse(id.has("nullable"), "SearchResultResponse.id not nullable");
        JsonNode label = schema.path("properties").path("label");
        assertEquals("string", label.path("type").asText(), "SearchResultResponse.label type");
        assertEquals(RESULT_LABEL_DESCRIPTION, label.path("description").asText(),
                "SearchResultResponse.label description");
        assertFalse(label.has("nullable"), "SearchResultResponse.label not nullable");
        JsonNode context = schema.path("properties").path("context");
        assertEquals("string", context.path("type").asText(), "SearchResultResponse.context type");
        assertEquals(RESULT_CONTEXT_DESCRIPTION, context.path("description").asText(),
                "SearchResultResponse.context description");
        assertFalse(context.has("nullable"), "SearchResultResponse.context not nullable");
    }

    private void assertArrayProperty(JsonNode property, String description) throws Exception {
        assertEquals("array", property.path("type").asText(), "SearchResponse array type");
        assertEquals(description, property.path("description").asText(), "SearchResponse array description");
        assertEquals("#/components/schemas/SearchResultResponse", property.path("items").path("$ref").asText(),
                "SearchResponse array item ref");
        assertFalse(property.has("nullable"), "SearchResponse array not nullable");
    }

    private void assertResult(JsonNode group, int index, long id, String label, String context) {
        assertTrue(group.isArray(), "result group array for " + label);
        assertEquals(index + 1, group.size(), "result group size for " + label);
        assertEquals(id, group.get(index).path("id").longValue(), "result id for " + label);
        assertEquals(label, group.get(index).path("label").asText(), "result label for " + label);
        assertEquals(context, group.get(index).path("context").asText(), "result context for " + label);
        assertEquals(RESULT_PROPERTIES, fieldNames(group.get(index)), "result properties");
    }

    private void assertIdOrder(JsonNode group, long firstId, long secondId, String label) {
        assertEquals(firstId, group.get(0).path("id").longValue(), label + " first id");
        assertEquals(secondId, group.get(1).path("id").longValue(), label + " second id");
    }

    private void assertIdOrder(JsonNode group, long firstId, long secondId, long thirdId, String label) {
        assertEquals(firstId, group.get(0).path("id").longValue(), label + " first id");
        assertEquals(secondId, group.get(1).path("id").longValue(), label + " second id");
        assertEquals(thirdId, group.get(2).path("id").longValue(), label + " third id");
    }

    private boolean containsId(JsonNode group, long id) {
        for (JsonNode result : group) {
            if (result.path("id").longValue() == id) {
                return true;
            }
        }
        return false;
    }

    private void assertEmptyGroups(JsonNode response, String... groups) {
        for (String group : groups) {
            assertTrue(response.path(group).isArray(), group + " array");
            assertEquals(0, response.path(group).size(), group + " empty");
        }
    }

    private void assertErrorShape(JsonNode error, String label) {
        assertTrue(error.isObject(), label + " error object");
        assertEquals(ERROR_PROPERTIES, fieldNames(error), label + " error properties");
        assertTrue(error.path("status").isIntegralNumber(), label + " status integral");
        assertTrue(error.path("message").isTextual(), label + " message text");
        assertTrue(error.path("fieldErrors").isObject(), label + " fieldErrors object");
    }

    private JsonNode search(String token, String query) throws Exception {
        var response = mockMvc.perform(get("/api/search").param("q", query)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        JsonNode body = tree(response.getContentAsString());
        assertEquals(RESPONSE_PROPERTIES, fieldNames(body), "search response properties");
        assertEquals(query.trim(), body.path("query").asText(), "trimmed query echo");
        return body;
    }

    private org.springframework.mock.web.MockHttpServletResponse rawRequest(Map<String, String> params,
            String token) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/search");
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + token);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }

    private long findPilotIdByName(String token, String name) throws Exception {
        return findIdByName(token, "/api/pilots", name);
    }

    private long findModelIdByName(String token, String name) throws Exception {
        return findIdByName(token, "/api/models", name);
    }

    private long findAirfieldIdByName(String token, String name) throws Exception {
        return findIdByName(token, "/api/airfields", name);
    }

    private long findBatteryIdByName(String token, String name) throws Exception {
        return findIdByName(token, "/api/batteries", name);
    }

    private long findIdByName(String token, String path, String name) throws Exception {
        var response = mockMvc.perform(get(path).param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        JsonNode page = tree(response.getContentAsString());
        for (JsonNode row : page.path("content")) {
            if (name.equals(row.path("name").asText())) {
                return row.path("id").longValue();
            }
        }
        throw new AssertionError("Missing " + path + " record named " + name);
    }

    private Map<String, Long> snapshotState() {
        Map<String, Long> snapshot = new LinkedHashMap<>();
        for (String table : List.of("pilots", "models", "airfields", "batteries", "flights", "audit_entries")) {
            snapshot.put(table, jdbcTemplate.queryForObject("select count(*) from " + table, Long.class));
        }
        return snapshot;
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new LinkedHashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> textSet(JsonNode array) {
        Set<String> values = new LinkedHashSet<>();
        array.forEach(node -> values.add(node.asText()));
        return values;
    }

    private List<String> textList(JsonNode array, String label) {
        List<String> values = new ArrayList<>();
        array.forEach(node -> values.add(node.asText()));
        return values;
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private long createPilot(String name, String description, String registration) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        if (description != null) {
            body.put("description", description);
        }
        if (registration != null) {
            body.put("registration", registration);
        }
        String response = mockMvc.perform(json(post("/api/pilots"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void addManager(String token, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), token)
                        .content(MAPPER.writeValueAsString(Map.of("userId", userId))))
                .andExpect(status().isOk());
    }

    private long createModel(long pilotId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("status", "READY");
        body.put("type", "PLANE");
        String response = mockMvc.perform(json(post("/api/models"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void addPilotToModel(long modelId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createAirfield(String name, String madbId, String visibility, Long ownerPilotId,
            double latitude, double longitude) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        body.put("visibility", visibility);
        if (madbId != null) {
            body.put("madbId", madbId);
        }
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        String response = mockMvc.perform(json(post("/api/airfields"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void shareAirfield(String token, long airfieldId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/airfields/{id}/shares", airfieldId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createBattery(long pilotId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("cellCount", 3);
        body.put("capacity", 2200);
        body.put("cRating", 20);
        String response = mockMvc.perform(json(post("/api/batteries"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void addPilotToBattery(long batteryId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createFlight(long pilotId, long modelId, long airfieldId, List<Long> batteryIds,
            String event, String weather, String takeoffAt, int durationSeconds) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("modelId", modelId);
        body.put("airfieldId", airfieldId);
        body.put("batteryIds", batteryIds);
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", 1);
        if (event != null) {
            body.put("event", event);
        }
        if (weather != null) {
            body.put("weather", weather);
        }
        String response = mockMvc.perform(json(post("/api/flights"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private Account createAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Account(username, tree(response).path("userId").longValue());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return tree(response).path("token").asText();
    }

    private void role(String token, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), token)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private record Account(String username, long userId) {
    }
}
