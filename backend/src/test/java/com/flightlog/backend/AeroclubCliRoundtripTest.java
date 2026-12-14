package com.flightlog.backend;

import static com.flightlog.backend.AeroclubApiSupport.MAPPER;
import static com.flightlog.backend.AeroclubApiSupport.airfieldIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.airfield.AeroclubSource;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.airfield.AirfieldType;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Runs the real {@code tools/aeroclub_sync.py} CLI against a public ADMIN export and sends its generated
 * file through the public backup preview and import API in Merge mode. The Python tool and the Java contract
 * therefore cannot drift apart unnoticed. The Source response and all local data are synthetic.
 */
@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=roundtrip-admin",
        "flightlog.bootstrap-admin.password=RoundtripAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:aeroclub-cli-roundtrip;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AeroclubCliRoundtripTest {
    private static final String PASSWORD = "RoundtripAdmin2026!";
    private static final String SENTINEL = "SENTINEL-PRIVATE-VALUE-9f3a";
    private static final Path TOOL = Path.of("..", "tools", "aeroclub_sync.py").toAbsolutePath().normalize();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private AircraftModelRepository models;
    @Autowired
    private FlightRepository flights;
    @Autowired
    private AuditEntryRepository audits;

    @Test
    void cliOutputMergesThroughTheBackendAndAnUnchangedRerunIsANoOp() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        Pilot owner = pilots.saveAndFlush(new Pilot("RT owner", null, null));
        Pilot recipient = pilots.saveAndFlush(new Pilot("RT recipient", null, null));
        Airfield link = airfields.saveAndFlush(field("rt-link", "Alpha Local", 47.5, 13.5, 321.0, null));
        link.updatePrivacy(owner, AirfieldVisibility.PRIVATE);
        link.addShare(recipient);
        link = airfields.saveAndFlush(link);
        Airfield linked = airfields.saveAndFlush(linkedField("rt-linked", "Gamma Club", 46.0, 12.0, 100.0,
                "0103", "Gamma Club", null));
        airfields.saveAndFlush(linkedField("rt-conflict", "Delta Local", 45.0, 11.0, null, "0104", "Delta Club",
                null));
        airfields.saveAndFlush(linkedField("rt-conflict-local", "Eps Local", 44.0, 10.0, null, "0105",
                "Eps Club", null));
        Airfield gone = airfields.saveAndFlush(linkedField("rt-gone", "Gone Field", 43.0, 9.0, 5.0, "0199",
                "Gone Field", null));
        AircraftModel model = models.saveAndFlush(new AircraftModel(owner, "RT model", LocalDate.of(2024, 1, 1),
                ModelStatus.READY, ModelType.PLANE));
        Flight flight = new Flight(owner, link, model, Set.of());
        flight.setTransferKey("rt-flight");
        flight.setFlightDetails(Instant.parse("2025-05-05T10:00:00Z"), 300, "RT history", null);
        flight = flights.saveAndFlush(flight);
        long airfieldCount = airfields.count();
        long flightCount = flights.count();

        ArrayNode source = MAPPER.createArrayNode();
        source.add(club("0101", "Alpha Source", 47.5, 13.5, null, "https://alpha.example/"));
        source.add(club("0102", "Beta New", 47.0, 13.0, "https://oda.example/beta", null));
        source.add(club("0103", "Gamma Renamed", 46.0, 12.0, null, null));
        source.add(club("0104", "Delta Source", 45.0, 11.0, null, null));
        source.add(club("0105", "Eps Source", 44.0, 10.0, null, null));
        String exported = api.exportRaw(token);
        long auditsBefore = audits.count();
        List<List<String>> decisions = List.of(
                List.of("0101", "link", "--airfield", "rt-link", "--website", "homepage", "--resolve", "name=local",
                        "--ack", "make_public"),
                List.of("0102", "create", "--website", "oda"),
                List.of("0103", "link", "--airfield", "rt-linked"),
                List.of("0104", "link", "--airfield", "rt-conflict", "--resolve", "name=source"),
                List.of("0105", "link", "--airfield", "rt-conflict-local", "--resolve", "name=local"));

        String file = generate("first", exported, source, decisions);
        assertCompleteVersionOneShape(file, Set.of("rt-link", "aeroclub-0102", "rt-linked", "rt-conflict",
                "rt-conflict-local"));
        assertFalse(file.contains(SENTINEL), "no unrelated source data reaches the Merge file");
        assertFalse(file.contains("passwordHash"));
        api.preview(file, token, "replace").andExpect(status().isBadRequest());
        JsonNode preview = api.json(api.preview(file, token, "merge").andExpect(status().isOk()));
        assertEquals(1, preview.at("/collections/airfields/create").asInt());
        assertEquals(4, preview.at("/collections/airfields/update").asInt());
        api.importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());

        assertEquals(airfieldCount + 1, airfields.count(), "a missing or unchanged source club deletes nothing");
        assertEquals(flightCount, flights.count());
        Flight flightAfter = flights.findById(flight.getId()).orElseThrow();
        assertEquals("rt-flight", flightAfter.getTransferKey(), "stable flight identity");
        assertEquals(link.getId(), flightAfter.getAirfield().getId(), "the flight still references its airfield");
        Airfield linkAfter = byKey("rt-link");
        assertEquals(link.getId(), linkAfter.getId(), "stable airfield identity");
        assertEquals("Alpha Local", linkAfter.getName(), "keep-local conflict choice");
        assertEquals(321.0, linkAfter.getElevationMeters(), "local-only field preserved");
        assertEquals(AirfieldVisibility.PUBLIC, linkAfter.getVisibility(), "explicit link makes a private field public");
        assertEquals(owner.getId(), linkAfter.getOwnerPilot().getId());
        assertEquals(Set.of(recipient.getId()), idsOf(linkAfter));
        assertEquals("https://alpha.example/", linkAfter.getWebsiteUrl());
        assertEquals("Alpha Source", linkAfter.getAeroclub().getBaselineName(), "baseline holds the reviewed value");
        Airfield linkedAfter = byKey("rt-linked");
        assertEquals(linked.getId(), linkedAfter.getId());
        assertEquals("Gamma Renamed", linkedAfter.getName(), "source-only update");
        assertEquals(100.0, linkedAfter.getElevationMeters());
        assertEquals("Gamma Renamed", linkedAfter.getAeroclub().getBaselineName());
        assertEquals("Delta Source", byKey("rt-conflict").getName(), "use-source conflict choice");
        assertEquals("Eps Local", byKey("rt-conflict-local").getName());
        assertEquals("Eps Source", byKey("rt-conflict-local").getAeroclub().getBaselineName());
        Airfield created = byKey("aeroclub-0102");
        assertEquals(AirfieldVisibility.PUBLIC, created.getVisibility());
        assertEquals("https://oda.example/beta", created.getWebsiteUrl());
        Airfield goneAfter = byKey("rt-gone");
        assertEquals(gone.getId(), goneAfter.getId());
        assertEquals("Gone Field", goneAfter.getName());
        assertEquals("0199", goneAfter.getAeroclub().getClubId());
        assertEquals(auditsBefore + 1, audits.count(), "one Merge audit entry");

        // Unchanged rerun from a fresh export. The source loses clubs 0104 and 0105; nothing is deleted.
        ArrayNode reduced = MAPPER.createArrayNode();
        source.forEach(item -> {
            String id = item.at("/data/id").asText();
            if (!id.equals("0104") && !id.equals("0105")) {
                reduced.add(item);
            }
        });
        String second = api.exportRaw(token);
        String rerun = generate("rerun", second, reduced, List.of(
                List.of("0101", "link", "--airfield", "rt-link", "--website", "homepage"),
                List.of("0102", "link", "--airfield", "aeroclub-0102", "--website", "oda"),
                List.of("0103", "link", "--airfield", "rt-linked")));
        JsonNode rerunPreview = api.json(api.preview(rerun, token, "merge").andExpect(status().isOk()));
        assertEquals(0, rerunPreview.at("/collections/airfields/create").asInt());
        assertEquals(0, rerunPreview.at("/collections/airfields/update").asInt());
        assertEquals(3, rerunPreview.at("/collections/airfields/noOp").asInt());
        long auditsAfter = audits.count();
        api.importFile(rerun, token, rerunPreview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals(auditsAfter, audits.count(), "the rerun writes no audit history");
        assertEquals(MAPPER.readTree(second).path("airfields"), api.exportJson(token).path("airfields"));
        assertEquals("Delta Source", byKey("rt-conflict").getName(), "a disappeared source club deletes nothing");
    }

    @Test
    void localWebsiteClearAndSourceWebsiteRemovalSurviveTheBackendMerge() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        String site = "https://site.example/";
        airfields.saveAndFlush(linkedField("rt-removed", "Removed Site", 42.0, 8.0, 7.0, "0301", "Removed Site",
                site));
        airfields.saveAndFlush(linkedField("rt-cleared", "Cleared Site", 41.0, 7.0, 8.0, "0302", "Cleared Site",
                site));
        airfields.saveAndFlush(linkedField("rt-edited", "Edited Site", 40.0, 6.0, 9.0, "0303", "Edited Site",
                site));
        Airfield edited = byKey("rt-edited");
        edited.update("Edited Site", 40.0, 6.0, new AirfieldMetadata.Values(9.0, Set.of(), "https://local.example/",
                null));
        airfields.saveAndFlush(edited);
        Airfield cleared = byKey("rt-cleared");
        cleared.update("Cleared Site", 41.0, 7.0, new AirfieldMetadata.Values(8.0, Set.of(), null, null));
        airfields.saveAndFlush(cleared);
        ArrayNode source = MAPPER.createArrayNode();
        source.add(club("0301", "Removed Site", 42.0, 8.0, null, null));
        source.add(club("0302", "Cleared Site", 41.0, 7.0, null, site));
        source.add(club("0303", "Edited Site", 40.0, 6.0, null, null));
        String file = generate("website", api.exportRaw(token), source, List.of(
                List.of("0301", "link", "--airfield", "rt-removed", "--website", "none"),
                List.of("0302", "link", "--airfield", "rt-cleared", "--website", "homepage"),
                List.of("0303", "link", "--airfield", "rt-edited", "--website", "none", "--resolve",
                        "websiteUrl=local")));
        JsonNode preview = api.json(api.preview(file, token, "merge").andExpect(status().isOk()));
        api.importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());

        Airfield removed = byKey("rt-removed");
        assertNull(removed.getWebsiteUrl(), "an unedited local website follows the source removal");
        assertNull(removed.getAeroclub().getBaselineWebsiteUrl());
        Airfield clearedAfter = byKey("rt-cleared");
        assertNull(clearedAfter.getWebsiteUrl(), "a local clear is not refilled from the unchanged source");
        assertEquals(site, clearedAfter.getAeroclub().getBaselineWebsiteUrl());
        assertEquals(8.0, clearedAfter.getElevationMeters());
        Airfield editedAfter = byKey("rt-edited");
        assertEquals("https://local.example/", editedAfter.getWebsiteUrl(), "keep-local resolution");
        assertNull(editedAfter.getAeroclub().getBaselineWebsiteUrl());
    }

    @Test
    void anUnchangedRerunAfterAReplaceRestoreIsStillANoOp() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        airfields.saveAndFlush(field("rt-replace", "Replace Local", 39.0, 5.0, 12.0, null));
        ArrayNode source = MAPPER.createArrayNode();
        source.add(club("0201", "Replace Local", 39.0, 5.0, null, null));
        source.add(club("0202", "Replace New", 38.0, 4.0, null, "https://replace.example/"));
        List<List<String>> decisions = List.of(
                List.of("0201", "link", "--airfield", "rt-replace"),
                List.of("0202", "create", "--website", "homepage"));
        String file = generate("replace-first", api.exportRaw(token), source, decisions);
        JsonNode preview = api.json(api.preview(file, token, "merge").andExpect(status().isOk()));
        api.importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());

        String backup = api.exportRaw(token);
        JsonNode replacePreview = api.json(api.preview(backup, token, "replace").andExpect(status().isOk()));
        api.importFile(backup, token, replacePreview.path("previewToken").asText(), "replace", true)
                .andExpect(status().isOk());
        String freshToken = api.login("roundtrip-admin");
        JsonNode restored = api.exportJson(freshToken);
        assertEquals("0202", airfieldIn(restored, "aeroclub-0202").at("/aeroclub/clubId").asText());

        String rerun = generate("replace-rerun", api.exportRaw(freshToken), source, List.of(
                List.of("0201", "link", "--airfield", "rt-replace"),
                List.of("0202", "link", "--airfield", "aeroclub-0202", "--website", "homepage")));
        JsonNode rerunPreview = api.json(api.preview(rerun, freshToken, "merge").andExpect(status().isOk()));
        assertEquals(0, rerunPreview.at("/collections/airfields/update").asInt());
        assertEquals(0, rerunPreview.at("/collections/airfields/create").asInt());
        assertEquals(2, rerunPreview.at("/collections/airfields/noOp").asInt());
        long auditsBefore = audits.count();
        api.importFile(rerun, freshToken, rerunPreview.path("previewToken").asText(), "merge")
                .andExpect(status().isOk());
        assertEquals(auditsBefore, audits.count());
    }

    @Test
    void linksTheToolAcceptsPreviewWithoutErrorAndRejectedLinksStayOutOfTheFile() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        String acceptedOda = "https://oda.example/k\u00e4se?q=[1]";
        ArrayNode source = MAPPER.createArrayNode();
        source.add(club("0401", "Url Control", 37.0, 3.0, acceptedOda, "https://good.example/%C3%A4"));
        source.add(club("0402", "Url Underscore", 36.0, 2.0, acceptedOda, "https://my_club.example/"));
        source.add(club("0403", "Url Unicode Host", 35.0, 1.0, "https://oda.example/a|b",
                "https://mfc-k\u00f6flach.example/"));
        String file = generate("urls", api.exportRaw(token), source, List.of(
                List.of("0401", "create", "--website", "homepage"),
                List.of("0402", "create", "--website", "oda"),
                List.of("0403", "create", "--website", "none")));

        JsonNode root = MAPPER.readTree(file);
        assertEquals(acceptedOda, airfieldIn(root, "aeroclub-0402").at("/aeroclub/odaLink").asText());
        assertFalse(file.contains("my_club"), "a link the backend rejects is never written");
        assertFalse(file.contains("flach.example"));
        assertFalse(file.contains("a|b"));
        JsonNode preview = api.json(api.preview(file, token, "merge").andExpect(status().isOk()));
        assertEquals(3, preview.at("/collections/airfields/create").asInt());
        api.importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals(acceptedOda, byKey("aeroclub-0402").getWebsiteUrl());
    }

    @Test
    void utf16BoundaryValuesTheToolAcceptsPreviewAndImportWhileIpAndOverlongLinksAreDropped() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        String emoji = "\uD83D\uDE00";
        String maxName = emoji.repeat(60);
        String domainUrl = "https://club-\u0061.example/club";
        String maxUrl = "https://x.example/" + emoji.repeat(1015);
        assertEquals(2048, maxUrl.length());
        ArrayNode source = MAPPER.createArrayNode();
        ObjectNode boundary = club("0501", maxName, 37.0, 3.0, domainUrl, null);
        ((ObjectNode) boundary.get("data")).put("vereinsnummer", emoji.repeat(32));
        ((ObjectNode) boundary.get("data")).put("zvr", emoji.repeat(33));
        source.add(boundary);
        source.add(club("0502", "Url Max", 36.0, 2.0, null, maxUrl));
        source.add(club("0503", "Url Rejected", 35.0, 1.0, "https://[fe80::1%en0]/club",
                maxUrl + emoji));
        String file = generate("utf16", api.exportRaw(token), source, List.of(
                List.of("0501", "create", "--website", "oda"),
                List.of("0502", "create", "--website", "homepage"),
                List.of("0503", "create", "--website", "none")));

        JsonNode root = MAPPER.readTree(file);
        assertEquals(domainUrl, airfieldIn(root, "aeroclub-0501").path("websiteUrl").asText());
        assertEquals(maxName, airfieldIn(root, "aeroclub-0501").path("name").asText());
        assertEquals(emoji.repeat(32), airfieldIn(root, "aeroclub-0501").at("/aeroclub/vereinsnummer").asText());
        assertTrue(airfieldIn(root, "aeroclub-0501").at("/aeroclub/zvr").isNull(), "an over-long zvr is dropped");
        assertEquals(maxUrl, airfieldIn(root, "aeroclub-0502").path("websiteUrl").asText());
        assertFalse(file.contains("fe80"), "an IP-literal link is never written");
        JsonNode preview = api.json(api.preview(file, token, "merge").andExpect(status().isOk()));
        assertEquals(3, preview.at("/collections/airfields/create").asInt());
        api.importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals(domainUrl, byKey("aeroclub-0501").getWebsiteUrl());
        assertEquals(maxUrl, byKey("aeroclub-0502").getWebsiteUrl());
    }

    @Test
    void everyValueTheToolAcceptsSatisfiesTheBackendRulesOverARealCorpus() throws Exception {
        String emoji = "\uD83D\uDE00";
        String longHost = "https://x.example/";
        List<String> acceptedUrls = List.of("https://example.org/a", "http://example.org:8080/x?y=1",
                "HTTPS://Example.org", "https://x.example/\u00e4", "https://x.example/%C3%A4",
                "https://x.example/p?q=[1]#f[1]", "https://example.org./", "https://x.example:/",
                "http://localhost:8080/", longHost + "a".repeat(2048 - longHost.length()),
                longHost + emoji.repeat((2048 - longHost.length()) / 2));
        // IP literals are neither Aeroclub source links nor ordinary airfield websites any more.
        List<String> ipLiteralUrls = List.of("http://127.0.0.1:8080/x", "http://10.0.0.1/", "http://[::1]/x",
                "https://[2001:db8::1]:8443/", "https://[fe80::1%en0]/", "https://[fe80::1%1]/",
                "https://[fe80::1%a_b.c]/", "http://123/");
        List<String> rejectedUrls = List.of("https://[fe80::1%en-0]/club", "https://[fe80::1%\u00e4]/",
                "https://[fe80::1%~]/", "https://[fe80::1%!]/", "https://[fe80::1%]/", "https://[fe80::1%en 0]/",
                "https://[fe80::1%en0%en1]/", longHost + "a".repeat(2049 - longHost.length()),
                longHost + emoji.repeat(1016), longHost + emoji.repeat(1100), "https://my_club.at/",
                "https://mfc-k\u00f6flach.at/", "https://x.example/a|b", "https://x.example/%zz",
                "https://x.example/{a}", "https://x.example/a[1]", "https://user:pw@example.org/",
                "javascript:alert(1)", "ftp://example.org/", "https://x.example/p#a#b", "http://999.1.1.1/");
        List<String> corpus = new ArrayList<>(acceptedUrls);
        corpus.addAll(ipLiteralUrls);
        corpus.addAll(rejectedUrls);
        List<String> accepted = toolAccepted("url", corpus);
        assertEquals(acceptedUrls, accepted, "the tool accepts exactly the valid domain-name controls");
        for (String url : accepted) {
            assertEquals(url, AirfieldMetadata.normalizeWebsiteUrl(url), "the backend keeps " + url);
            assertTrue(url.length() <= 2048);
        }
        for (String url : ipLiteralUrls) {
            assertThrows(RuntimeException.class, () -> AirfieldMetadata.normalizeAirfieldWebsiteUrl(url),
                    "the backend rejects an IP website: " + url);
        }
        for (String url : accepted) {
            assertEquals(url, AirfieldMetadata.normalizeAirfieldWebsiteUrl(url), "the backend keeps " + url);
        }
        for (String url : rejectedUrls) {
            if (url.startsWith("https://[fe80") || url.length() > 2048) {
                assertThrows(RuntimeException.class, () -> AirfieldMetadata.normalizeWebsiteUrl(url), url);
            }
        }
        List<String> names = List.of("a".repeat(120), emoji.repeat(60), "a".repeat(121), emoji.repeat(61),
                "a".repeat(119) + emoji);
        assertEquals(List.of(names.get(0), names.get(1)), toolAccepted("name", names));
        List<String> identifiers = List.of("a".repeat(64), emoji.repeat(32), "a".repeat(65), emoji.repeat(33),
                "a".repeat(63) + emoji);
        assertEquals(List.of(identifiers.get(0), identifiers.get(1)), toolAccepted("identifier", identifiers));
        for (String value : List.of(names.get(0), names.get(1))) {
            assertTrue(value.length() <= 120 && !value.isBlank());
        }
        for (String value : List.of(identifiers.get(0), identifiers.get(1))) {
            assertTrue(value.length() <= 64);
        }
    }

    private static final List<String> IP_WEBSITES = List.of("http://127.0.0.1/", "http://192.168.0.5:8080/field",
            "http://127.0.0.0001/", "http://123/", "http://2130706433/", "  http://10.0.0.1/  ",
            "http://[::1]/", "https://[2001:db8::1]:8443/a", "https://[fe80::1%en0]/", "https://[fe80::1%25en0]/",
            "http://[::ffff:192.168.0.1]/", "http://[::1.2.3.4]/", "http://[::1.2.3.04]/",
            "http://[::ffff:192.168.000.001]:8080/", "http://[fe80::01.2.3.4%eth0]/");
    private static final List<String> DOMAIN_WEBSITES = List.of("https://example.org/a",
            "  https://example.org/a  ", "HTTPS://Example.org", "https://example.org./", "http://localhost:8080/",
            "https://123.example/", "https://xn--kflach-wxa.at/", "https://a.example:2147483647/");
    private static final List<String> OTHER_INVALID_WEBSITES = List.of("javascript:alert(1)",
            "https://user:pass@example.org/", "https://example.org/" + "a".repeat(2030), "http://1.2.3.4./",
            "http://999.1.1.1/", "https://a.example:2147483648/");

    @Test
    void theToolAndTheBackendAcceptExactlyTheSameLocalWebsitesAndSourceLinksAreDomainOnly() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("roundtrip-admin");
        List<String> corpus = new ArrayList<>(IP_WEBSITES);
        corpus.addAll(DOMAIN_WEBSITES);
        corpus.addAll(OTHER_INVALID_WEBSITES);
        String zeros = "0".repeat(1900);
        corpus.addAll(List.of("http://a.example:" + zeros + "8080/", "http://a.example:" + zeros + "65535/",
                "http://a.example:" + zeros + "65536/", "http://a.example:" + zeros + "2147483647/",
                "http://a.example:" + zeros + "2147483648/", "http://127.0.0.1:" + zeros + "80/",
                "http://[::1]:" + zeros + "80/", "http://a.example:" + "0".repeat(2048 - 19) + "/"));
        List<String> toolAccepted = toolAccepted("website", corpus);
        List<String> backendCreate = new ArrayList<>();
        List<String> backendMerge = new ArrayList<>();
        int index = 0;
        for (String url : corpus) {
            index++;
            ObjectNode create = MAPPER.createObjectNode();
            create.put("name", "Parity " + index);
            create.put("latitude", 40.0);
            create.put("longitude", 8.0);
            create.put("websiteUrl", url);
            int createStatus = mockMvc.perform(post("/api/airfields")
                    .header(HttpHeaders.AUTHORIZATION, AeroclubApiSupport.bearer(token))
                    .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(create)))
                    .andReturn().getResponse().getStatus();
            assertTrue(createStatus == 201 || createStatus == 400, url + " create status " + createStatus);
            if (createStatus == 201) {
                backendCreate.add(url);
            }
            ObjectNode record = AeroclubApiSupport.airfieldRecord("parity-" + index, "Parity " + index, 41.0, 9.0);
            record.put("websiteUrl", url);
            int mergeStatus = api.preview(plainBackup(record), token, "merge").andReturn().getResponse()
                    .getStatus();
            assertTrue(mergeStatus == 200 || mergeStatus == 400, url + " merge status " + mergeStatus);
            if (mergeStatus == 200) {
                backendMerge.add(url);
            }
        }
        assertEquals(toolAccepted, backendCreate, "the tool and ordinary create agree");
        assertEquals(toolAccepted, backendMerge, "the tool and backup Merge preview agree");
        assertTrue(toolAccepted.containsAll(List.of("http://a.example:" + zeros + "8080/",
                "http://a.example:" + zeros + "2147483647/", "https://a.example:2147483647/")));
        for (String url : IP_WEBSITES) {
            assertFalse(toolAccepted.contains(url), url);
        }
        for (String url : DOMAIN_WEBSITES) {
            assertTrue(toolAccepted.contains(url), url);
        }
        // The same hosts as an Aeroclub source link: IP values are rejected, valid domains accepted.
        int link = 0;
        for (String url : corpus) {
            link++;
            ObjectNode record = AeroclubApiSupport.airfieldRecord("link-" + link, "Link " + link, 42.0, 10.0);
            record.set("aeroclub", AeroclubApiSupport.aeroclub("9" + link, "Link " + link, 42.0, 10.0, url));
            int status = api.preview(plainBackup(record), token, "merge").andReturn().getResponse().getStatus();
            boolean domainAtSourcePortLimit = DOMAIN_WEBSITES.contains(url) && !url.startsWith(" ")
                    && !url.endsWith(" ") && !url.contains("2147483647");
            if (IP_WEBSITES.contains(url) || OTHER_INVALID_WEBSITES.contains(url)) {
                assertEquals(400, status, "source link rejected: " + url);
            } else if (domainAtSourcePortLimit) {
                assertEquals(200, status, "valid domain source link accepted: " + url);
            }
        }
    }

    private static String plainBackup(ObjectNode airfield) throws IOException {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("formatVersion", 1);
        for (String collection : AeroclubApiSupport.COLLECTIONS) {
            root.putArray(collection);
        }
        ((ArrayNode) root.get("airfields")).add(airfield);
        return MAPPER.writeValueAsString(root);
    }

    private List<String> toolAccepted(String kind, List<String> values) throws Exception {
        String script = String.join("\n",
                "import json, sys",
                "sys.path.insert(0, sys.argv[1])",
                "import aeroclub_sync as t",
                "kind = sys.argv[2]",
                "out = []",
                "for v in json.loads(sys.stdin.buffer.read().decode('utf-8')):",
                "    if kind == 'url':",
                "        r = t.safe_url(v)",
                "    elif kind == 'website':",
                "        r = v if t.valid_local_website(v) else None",
                "    elif kind == 'name':",
                "        e = t.sanitize_source([{'id': '1', 'vereinsname': v}])['entries'][0]",
                "        r = e['name']",
                "    else:",
                "        r = t.identifier(v, False)",
                "    if r is not None:",
                "        out.append(r)",
                "sys.stdout.buffer.write(json.dumps(out).encode('utf-8'))");
        ProcessBuilder builder = new ProcessBuilder("python3", "-c", script, TOOL.getParent().toString(), kind);
        builder.environment().put("PYTHONDONTWRITEBYTECODE", "1");
        Process process = builder.start();
        process.getOutputStream().write(MAPPER.writeValueAsBytes(values));
        process.getOutputStream().close();
        byte[] output = process.getInputStream().readAllBytes();
        String error = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "the tool finished");
        assertEquals(0, process.exitValue(), "tool probe failed: " + error);
        List<String> result = new ArrayList<>();
        MAPPER.readTree(output).forEach(node -> result.add(node.asText()));
        return result;
    }

    // ------------------------------------------------------------------ CLI driver

    private String generate(String tag, String backup, ArrayNode source, List<List<String>> decisions)
            throws Exception {
        Path dir = Files.createTempDirectory("aeroclub-roundtrip-");
        try {
            Path backupFile = dir.resolve("backup.json");
            Files.writeString(backupFile, backup, StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("response.json"), MAPPER.writeValueAsString(source),
                    StandardCharsets.UTF_8);
            Path snapshot = dir.resolve("snapshot.json");
            Path review = dir.resolve("review.json");
            Path out = dir.resolve("merge.json");
            cli("snapshot", "--response-file", dir.resolve("response.json").toString(), "--out", snapshot.toString());
            cli("review", "start", "--snapshot", snapshot.toString(), "--backup", backupFile.toString(), "--out",
                    review.toString());
            for (List<String> decision : decisions) {
                List<String> args = new ArrayList<>(List.of("review", "decide", review.toString(), "--entry",
                        decision.get(0), "--action", decision.get(1)));
                args.addAll(decision.subList(2, decision.size()));
                cli(args.toArray(String[]::new));
            }
            cli("review", "finalize", review.toString(), "--snapshot", snapshot.toString(), "--backup",
                    backupFile.toString(), "--confirm");
            cli("generate", "--review", review.toString(), "--snapshot", snapshot.toString(), "--backup",
                    backupFile.toString(), "--out", out.toString());
            return Files.readString(out, StandardCharsets.UTF_8);
        } finally {
            try (var files = Files.list(dir)) {
                files.forEach(path -> path.toFile().delete());
            }
            Files.deleteIfExists(dir);
        }
    }

    private void cli(String... arguments) throws IOException, InterruptedException {
        assertTrue(Files.isRegularFile(TOOL), "the CLI must exist at " + TOOL);
        List<String> command = new ArrayList<>(List.of("python3", TOOL.toString()));
        command.addAll(List.of(arguments));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().put("PYTHONDONTWRITEBYTECODE", "1");
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "the CLI finished");
        assertEquals(0, process.exitValue(), "CLI " + arguments[0] + " " + arguments[1] + " failed: " + output);
    }

    // ------------------------------------------------------------------ fixtures and assertions

    private static ObjectNode club(String id, String name, double latitude, double longitude, String oda,
            String homepage) {
        ObjectNode data = MAPPER.createObjectNode();
        data.put("id", id);
        data.put("vereinsnummer", "V" + id);
        data.put("zvr", "Z" + id);
        data.put("vereinsname", name);
        data.put("oda_lat", Double.toString(latitude));
        data.put("oda_lng", Double.toString(longitude));
        data.put("oda_link", oda);
        data.put("homepage", homepage);
        data.put("iban", SENTINEL);
        data.put("email", SENTINEL);
        ObjectNode item = MAPPER.createObjectNode();
        item.put("lat", "11.111");
        item.put("lng", "22.222");
        item.set("data", data);
        return item;
    }

    private static Airfield field(String key, String name, double latitude, double longitude, Double elevation,
            String website) {
        Airfield airfield = new Airfield(name, latitude, longitude, new AirfieldMetadata.Values(elevation,
                Set.of(AirfieldType.CONVENTIONAL), website, null));
        airfield.setTransferKey(key);
        return airfield;
    }

    private static Airfield linkedField(String key, String name, double latitude, double longitude,
            Double elevation, String clubId, String baselineName, String website) {
        Airfield airfield = field(key, name, latitude, longitude, elevation, website);
        airfield.setAeroclub(new AeroclubSource(
                new AeroclubSource.Identifiers(clubId, "V" + clubId, "Z" + clubId),
                new AeroclubSource.Links(null, website),
                new AeroclubSource.Baseline(baselineName, latitude, longitude, website)));
        return airfield;
    }

    private Airfield byKey(String key) {
        return airfields.findAll().stream().filter(field -> key.equals(field.getTransferKey())).findFirst()
                .orElseThrow();
    }

    private Set<Long> idsOf(Airfield airfield) {
        Set<Long> ids = new java.util.HashSet<>();
        airfield.getSharedPilots().forEach(pilot -> ids.add(pilot.getId()));
        return ids;
    }

    private void assertCompleteVersionOneShape(String file, Set<String> airfieldKeys) throws IOException {
        JsonNode root = MAPPER.readTree(file);
        assertEquals(1, root.path("formatVersion").asInt());
        assertTrue(root.path("formatVersion").isInt());
        for (String collection : AeroclubApiSupport.COLLECTIONS) {
            assertTrue(root.path(collection).isArray(), collection + " is an array");
            if (!collection.equals("airfields")) {
                assertEquals(0, root.path(collection).size(), collection + " is empty");
            }
        }
        Set<String> keys = new java.util.HashSet<>();
        root.path("airfields").forEach(record -> keys.add(record.path("key").asText()));
        assertEquals(airfieldKeys, keys, "only selected airfield records");
        assertNotNull(root.get("airfieldMergePrecondition"));
        assertEquals(airfieldKeys.size(), root.at("/airfieldMergePrecondition/airfields").size());
    }
}
