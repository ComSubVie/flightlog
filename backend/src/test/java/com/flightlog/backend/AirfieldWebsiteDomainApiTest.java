package com.flightlog.backend;

import static com.flightlog.backend.AeroclubApiSupport.MAPPER;
import static com.flightlog.backend.AeroclubApiSupport.airfieldIn;
import static com.flightlog.backend.AeroclubApiSupport.bearer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.airfield.AirfieldType;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Airfield websites must use domain names, never IP addresses, through the public API and backup Merge and
 * Replace. Stored legacy IP websites stay readable and exportable. All data is synthetic.
 */
@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=website-admin",
        "flightlog.bootstrap-admin.password=WebsiteAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:airfield-website-domain;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AirfieldWebsiteDomainApiTest {
    private static final String PASSWORD = "WebsiteAdmin2026!";
    private static final String DOMAIN_MESSAGE = "Website URL must use a domain name, not an IP address";
    private static final List<String> IPV4 = List.of("http://127.0.0.1/", "http://192.168.0.5:8080/field",
            "http://127.0.0.0001/", "http://123/", "http://2130706433/", "  http://10.0.0.1/  ");
    private static final List<String> IPV6 = List.of("http://[::1]/", "https://[2001:db8::1]:8443/a",
            "https://[fe80::1%en0]/", "https://[fe80::1%25en0]/");
    private static final List<String> EMBEDDED = List.of("http://[::ffff:192.168.0.1]/", "http://[::1.2.3.4]/",
            "http://[::1.2.3.04]/", "http://[::ffff:192.168.000.001]:8080/", "http://[fe80::01.2.3.4%eth0]/");
    private static final List<String> IP_CORPUS = concat(IPV4, IPV6, EMBEDDED);
    private static final List<String> DOMAINS = List.of("https://example.org/a", "  https://example.org/a  ",
            "HTTPS://Example.org", "https://example.org./", "http://localhost:8080/", "https://123.example/",
            "https://xn--kflach-wxa.at/", "https://a.example:2147483647/");
    private static final List<String> OTHER_INVALID = List.of("javascript:alert(1)",
            "https://user:pass@example.org/", "https://example.org/" + "a".repeat(2049 - 20),
            "http://1.2.3.4./", "http://999.1.1.1/", "https://a.example:2147483648/");
    private static final String LEGACY_IPV4 = "http://192.168.0.5:8080/field";
    private static final String LEGACY_IPV6 = "http://[::ffff:192.168.0.1]/";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private UserAccountRepository users;
    @Autowired
    private AuditEntryRepository audits;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private static List<String> concat(List<String>... lists) {
        List<String> all = new ArrayList<>();
        for (List<String> list : lists) {
            all.addAll(list);
        }
        return List.copyOf(all);
    }

    // ------------------------------------------------------------------ airfield-website-api

    @Test
    void createRejectsEveryIpWebsiteWithoutWritesAndAcceptsDomains() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        long fieldsBefore = airfields.count();
        long auditsBefore = audits.count();
        for (String ip : IP_CORPUS) {
            for (String token : List.of(actors.admin, actors.manager)) {
                String message = api.json(create(token, actors.owner.getId(), "Rejected", ip)
                        .andExpect(status().isBadRequest())).path("message").asText();
                assertEquals(DOMAIN_MESSAGE, message, ip);
            }
        }
        assertEquals(fieldsBefore, airfields.count(), "no airfield was added");
        assertEquals(auditsBefore, audits.count(), "no audit entry was added");

        int index = 0;
        for (String domain : DOMAINS) {
            index++;
            String token = index % 2 == 0 ? actors.admin : actors.manager;
            JsonNode created = api.json(create(token, actors.owner.getId(), "Domain " + index, domain)
                    .andExpect(status().isCreated()));
            assertEquals(domain.strip(), created.path("websiteUrl").asText(), domain);
            JsonNode read = api.json(mockMvc.perform(get("/api/airfields/" + created.path("id").asLong())
                    .header(HttpHeaders.AUTHORIZATION, bearer(actors.admin))).andExpect(status().isOk()));
            assertEquals(domain.strip(), read.path("websiteUrl").asText(), "never stored padded");
        }
        for (String blank : new String[] {null, "", "   "}) {
            JsonNode cleared = api.json(create(actors.admin, actors.owner.getId(), "Blank", blank)
                    .andExpect(status().isCreated()));
            assertTrue(cleared.path("websiteUrl").isNull(), "blank or null stores no website");
        }
        for (String invalid : OTHER_INVALID) {
            create(actors.admin, actors.owner.getId(), "Invalid", invalid).andExpect(status().isBadRequest());
        }
        ObjectNode omitted = airfieldBody("No website", null);
        omitted.remove("websiteUrl");
        omitted.put("ownerPilotId", actors.owner.getId());
        JsonNode none = api.json(mockMvc.perform(post("/api/airfields")
                .header(HttpHeaders.AUTHORIZATION, bearer(actors.admin)).contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(omitted))).andExpect(status().isCreated()));
        assertTrue(none.path("websiteUrl").isNull());
    }

    @Test
    void updateRejectsEveryIpWebsiteWithoutWritesAndAcceptsDomainsAndClears() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        Airfield field = airfields.saveAndFlush(owned("upd-" + actors.suffix, "Update field", actors.owner, null,
                AirfieldVisibility.PRIVATE));
        String path = "/api/airfields/" + field.getId();
        for (String token : List.of(actors.admin, actors.manager)) {
            String before = read(path, actors.admin);
            long auditsBefore = audits.count();
            for (String ip : IP_CORPUS) {
                String message = api.json(update(path, token, "Changed", ip).andExpect(status().isBadRequest()))
                        .path("message").asText();
                assertEquals(DOMAIN_MESSAGE, message, ip);
                assertEquals(before, read(path, actors.admin), "unchanged body after " + ip);
            }
            assertEquals(auditsBefore, audits.count(), "no audit entry was added");
        }
        for (String domain : DOMAINS) {
            JsonNode updated = api.json(update(path, actors.manager, "Domain", domain).andExpect(status().isOk()));
            assertEquals(domain.strip(), updated.path("websiteUrl").asText(), domain);
            assertEquals(domain.strip(), MAPPER.readTree(read(path, actors.admin)).path("websiteUrl").asText());
        }
        for (String invalid : OTHER_INVALID) {
            update(path, actors.admin, "Invalid", invalid).andExpect(status().isBadRequest());
        }
        assertEquals("https://a.example:2147483647/", airfields.findById(field.getId()).orElseThrow().getWebsiteUrl());
        for (String blank : new String[] {null, "", "   "}) {
            update(path, actors.admin, "Domain", "https://example.org/x").andExpect(status().isOk());
            JsonNode cleared = api.json(update(path, actors.admin, "Cleared", blank).andExpect(status().isOk()));
            assertTrue(cleared.path("websiteUrl").isNull());
            assertNull(airfields.findById(field.getId()).orElseThrow().getWebsiteUrl());
        }
    }

    @Test
    void authorizationIsCheckedBeforeTheWebsiteRule() throws Exception {
        Actors actors = actors();
        Airfield publicField = airfields.saveAndFlush(owned("auth-pub-" + actors.suffix, "Public field",
                actors.owner, null, AirfieldVisibility.PUBLIC));
        Airfield privateField = airfields.saveAndFlush(owned("auth-priv-" + actors.suffix, "Private field",
                actors.owner, null, AirfieldVisibility.PRIVATE));
        long fieldsBefore = airfields.count();
        long auditsBefore = audits.count();
        for (String ip : IP_CORPUS) {
            create(actors.viewer, actors.owner.getId(), "Viewer", ip).andExpect(status().isForbidden());
            create(actors.stranger, actors.owner.getId(), "Stranger", ip).andExpect(status().isForbidden());
            update("/api/airfields/" + publicField.getId(), actors.viewer, "Viewer", ip)
                    .andExpect(status().isForbidden());
            update("/api/airfields/" + publicField.getId(), actors.stranger, "Stranger", ip)
                    .andExpect(status().isForbidden());
            update("/api/airfields/" + privateField.getId(), actors.stranger, "Stranger", ip)
                    .andExpect(status().isNotFound());
        }
        assertEquals(fieldsBefore, airfields.count());
        assertEquals(auditsBefore, audits.count());
        assertNull(airfields.findById(publicField.getId()).orElseThrow().getWebsiteUrl());
        assertEquals("Public field", airfields.findById(publicField.getId()).orElseThrow().getName());
    }

    @Test
    void createKeepsTheOrdinaryValidationAndAuthorizationOrderAndChecksTheHostLast() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        long fieldsBefore = airfields.count();
        long auditsBefore = audits.count();
        long missingOwner = 987_654_321L;

        // Ordinary invalid metadata is 400 before the owner check, even for callers who are not authorized.
        List<ObjectNode> ordinary = new ArrayList<>();
        for (String website : List.of("javascript:alert(1)", "https://user:pass@example.org/")) {
            ordinary.add(createBody(actors.owner.getId(), airfieldBody("Ordinary", website)));
        }
        ObjectNode badMadb = createBody(actors.owner.getId(), airfieldBody("Ordinary", null));
        badMadb.put("madbId", "nope");
        ordinary.add(badMadb);
        ObjectNode badElevation = createBody(actors.owner.getId(), airfieldBody("Ordinary", null));
        badElevation.put("elevationMeters", 1e9);
        ordinary.add(badElevation);
        for (ObjectNode body : ordinary) {
            String expected = api.json(postBody(actors.admin, body).andExpect(status().isBadRequest()))
                    .path("message").asText();
            assertTrue(!expected.isBlank() && !expected.equals(DOMAIN_MESSAGE), expected);
            for (String token : List.of(actors.stranger, actors.manager)) {
                assertEquals(expected, api.json(postBody(token, body).andExpect(status().isBadRequest()))
                        .path("message").asText(), body.toString());
            }
            // A pilot who sets no owner at all is unauthorized, but ordinary validation still comes first.
            ObjectNode noOwner = body.deepCopy();
            noOwner.remove("ownerPilotId");
            assertEquals(expected, api.json(postBody(actors.manager, noOwner).andExpect(status().isBadRequest()))
                    .path("message").asText(), "no owner " + body);
            // A viewer is stopped by the role rule before any validation, as before.
            postBody(actors.viewer, body).andExpect(status().isForbidden());
            // ADMIN with a nonexistent owner: the metadata message wins over the owner message.
            ObjectNode missing = body.deepCopy();
            missing.put("ownerPilotId", missingOwner);
            assertEquals(expected, api.json(postBody(actors.admin, missing).andExpect(status().isBadRequest()))
                    .path("message").asText(), "missing owner " + body);
        }

        // Controls: an unauthorized caller with only an IP website is still 403, the authorized one 400.
        for (String ip : IP_CORPUS) {
            ObjectNode body = createBody(actors.owner.getId(), airfieldBody("Control", ip));
            postBody(actors.viewer, body).andExpect(status().isForbidden());
            postBody(actors.stranger, body).andExpect(status().isForbidden());
            assertEquals(DOMAIN_MESSAGE, api.json(postBody(actors.manager, body).andExpect(status().isBadRequest()))
                    .path("message").asText(), ip);
            assertEquals(DOMAIN_MESSAGE, api.json(postBody(actors.admin, body).andExpect(status().isBadRequest()))
                    .path("message").asText(), ip);
        }
        // Baseline precedence after the owner check: a missing owner and then an explicit null visibility.
        ObjectNode ipMissingOwner = createBody(missingOwner, airfieldBody("Control", "http://127.0.0.1/"));
        String ownerMessage = api.json(postBody(actors.admin, ipMissingOwner).andExpect(status().isBadRequest()))
                .path("message").asText();
        assertTrue(!ownerMessage.equals(DOMAIN_MESSAGE), ownerMessage);
        assertEquals(ownerMessage, api.json(postBody(actors.admin, createBody(missingOwner,
                airfieldBody("Control", "https://example.org/"))).andExpect(status().isBadRequest()))
                .path("message").asText(), "the owner message of a valid website is the same");
        for (String token : List.of(actors.admin, actors.manager)) {
            ObjectNode nullVisibility = createBody(actors.owner.getId(), airfieldBody("Control",
                    "http://127.0.0.1/"));
            nullVisibility.putNull("visibility");
            String visibilityMessage = api.json(postBody(token, nullVisibility).andExpect(status().isBadRequest()))
                    .path("message").asText();
            assertEquals("visibility must not be null", visibilityMessage);
        }
        assertEquals(fieldsBefore, airfields.count(), "no airfield was added");
        assertEquals(auditsBefore, audits.count(), "no audit entry was added");
    }

    // ------------------------------------------------------------------ airfield-website-legacy

    @Test
    void storedLegacyIpWebsitesStayReadableExportableAndChangeOnlyWhenTheWebsiteIsEdited() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        Airfield four = airfields.saveAndFlush(owned("leg4-" + actors.suffix, "Legacy four", actors.owner,
                LEGACY_IPV4, AirfieldVisibility.PRIVATE));
        Airfield six = airfields.saveAndFlush(owned("leg6-" + actors.suffix, "Legacy six", actors.owner,
                LEGACY_IPV6, AirfieldVisibility.PRIVATE));
        try {
            for (Airfield legacy : List.of(four, six)) {
                String path = "/api/airfields/" + legacy.getId();
                assertEquals(legacy.getWebsiteUrl(), MAPPER.readTree(read(path, actors.admin)).path("websiteUrl")
                        .asText(), "detail");
                assertEquals(legacy.getWebsiteUrl(), airfieldIn(api.exportJson(actors.admin), legacy.getTransferKey())
                        .path("websiteUrl").asText(), "export");
            }
            java.util.Map<Long, String> listed = new java.util.HashMap<>();
            for (int page = 0; page < 20; page++) {
                JsonNode list = MAPPER.readTree(mockMvc.perform(get("/api/airfields?size=100&page=" + page)
                        .header(HttpHeaders.AUTHORIZATION, bearer(actors.admin))).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString());
                list.path("content").forEach(item -> assertNull(
                        listed.put(item.path("id").asLong(), item.path("websiteUrl").asText()), "listed once"));
                if (list.path("content").size() < 100) {
                    break;
                }
            }
            assertEquals(LEGACY_IPV4, listed.get(four.getId()), "list: legacy four");
            assertEquals(LEGACY_IPV6, listed.get(six.getId()), "list: legacy six");

            String fourPath = "/api/airfields/" + four.getId();
            ObjectNode omit = airfieldBody("Renamed legacy", null);
            omit.remove("websiteUrl");
            JsonNode renamed = api.json(mockMvc.perform(put(fourPath)
                    .header(HttpHeaders.AUTHORIZATION, bearer(actors.manager)).contentType(MediaType.APPLICATION_JSON)
                    .content(MAPPER.writeValueAsString(omit))).andExpect(status().isOk()));
            assertEquals("Renamed legacy", renamed.path("name").asText());
            assertEquals(LEGACY_IPV4, renamed.path("websiteUrl").asText());
            assertEquals(LEGACY_IPV4, airfields.findById(four.getId()).orElseThrow().getWebsiteUrl());

            String before = read(fourPath, actors.admin);
            long auditsBefore = audits.count();
            for (String token : List.of(actors.admin, actors.manager)) {
                assertEquals(DOMAIN_MESSAGE, api.json(update(fourPath, token, "Resubmitted", LEGACY_IPV4)
                        .andExpect(status().isBadRequest())).path("message").asText());
            }
            assertEquals(before, read(fourPath, actors.admin));
            assertEquals(auditsBefore, audits.count());

            update(fourPath, actors.manager, "Fixed", "https://fixed.example/").andExpect(status().isOk());
            assertEquals("https://fixed.example/", airfields.findById(four.getId()).orElseThrow().getWebsiteUrl());
            update("/api/airfields/" + six.getId(), actors.manager, "Cleared", null).andExpect(status().isOk());
            assertNull(airfields.findById(six.getId()).orElseThrow().getWebsiteUrl());
        } finally {
            clearWebsite(four);
            clearWebsite(six);
        }
    }

    // ------------------------------------------------------------------ airfield-website-backup

    @Test
    void backupMergeAndReplaceRejectIpWebsitesAtomicallyAndKeepLegacyValuesWhenOmitted() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        Airfield a = airfields.saveAndFlush(owned("bk-a-" + actors.suffix, "Backup A", actors.owner,
                "https://a.example/", AirfieldVisibility.PRIVATE));
        Airfield b = airfields.saveAndFlush(owned("bk-b-" + actors.suffix, "Backup B", actors.owner,
                "https://b.example/", AirfieldVisibility.PRIVATE));
        try {
            String token = actors.admin;
            JsonNode export = api.exportJson(token);
            List<String> ipValues = List.of("http://192.168.0.5:8080/field", "https://[fe80::1%en0]/",
                    "http://[::1.2.3.04]/", "http://127.0.0.1/", "  http://10.0.0.1/  ");
            String domainFile = mutated(export, a, "Backup A renamed", b, "https://b2.example/");
            JsonNode domainPreview = api.json(api.preview(domainFile, token, "merge").andExpect(status().isOk()));
            String validToken = domainPreview.path("previewToken").asText();
            JsonNode replaceDomainPreview = api.json(api.preview(domainFile, token, "replace")
                    .andExpect(status().isOk()));
            String validReplaceToken = replaceDomainPreview.path("previewToken").asText();
            assertTrue(!validReplaceToken.isBlank() && !validReplaceToken.equals(validToken));
            String state = stateOf(api.exportRaw(token));
            long auditsBefore = audits.count();
            for (String ip : ipValues) {
                String badFile = mutated(export, a, "Backup A renamed", b, ip);
                for (String mode : List.of("merge", "replace")) {
                    assertTrue(api.json(api.preview(badFile, token, mode).andExpect(status().isBadRequest()))
                            .path("message").asText().contains("domain name"), mode + " " + ip);
                    assertEquals(state, stateOf(api.exportRaw(token)));
                    assertEquals(auditsBefore, audits.count());
                }
                // A preview token issued for an otherwise identical domain-based file cannot import it.
                assertTrue(api.json(api.importFile(badFile, token, validToken, "merge")
                        .andExpect(status().isBadRequest())).path("message").asText().contains("domain name"), ip);
                assertEquals(state, stateOf(api.exportRaw(token)));
                assertEquals(auditsBefore, audits.count());
                // The same holds for Replace with a Replace preview token issued for the domain twin file.
                assertTrue(api.json(api.importFile(badFile, token, validReplaceToken, "replace", true)
                        .andExpect(status().isBadRequest())).path("message").asText().contains("domain name"),
                        "replace import " + ip);
                assertEquals(state, stateOf(api.exportRaw(token)), "replace rollback " + ip);
                assertEquals(auditsBefore, audits.count());
            }
            assertEquals("Backup A", airfields.findById(a.getId()).orElseThrow().getName());
            assertEquals("https://b.example/", airfields.findById(b.getId()).orElseThrow().getWebsiteUrl());
        } finally {
            clearWebsite(a);
            clearWebsite(b);
        }
    }

    @Test
    void anExportHoldingALegacyIpWebsiteIsRejectedButAnOmittingMergeRecordKeepsIt() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        Airfield legacy = airfields.saveAndFlush(owned("bk-leg-" + actors.suffix, "Backup legacy", actors.owner,
                LEGACY_IPV4, AirfieldVisibility.PRIVATE));
        try {
            String token = actors.admin;
            String export = api.exportRaw(token);
            assertEquals(LEGACY_IPV4, airfieldIn(MAPPER.readTree(export), legacy.getTransferKey())
                    .path("websiteUrl").asText());
            String state = stateOf(export);
            long auditsBefore = audits.count();
            for (String mode : List.of("merge", "replace")) {
                assertTrue(api.json(api.preview(export, token, mode).andExpect(status().isBadRequest()))
                        .path("message").asText().contains("domain name"), mode);
                assertEquals(state, stateOf(api.exportRaw(token)));
                assertEquals(auditsBefore, audits.count());
            }
            assertEquals(LEGACY_IPV4, airfields.findById(legacy.getId()).orElseThrow().getWebsiteUrl());

            ObjectNode omitting = (ObjectNode) MAPPER.readTree(MAPPER.writeValueAsString(
                    airfieldIn(MAPPER.readTree(export), legacy.getTransferKey())));
            omitting.remove("websiteUrl");
            omitting.put("name", "Backup legacy renamed");
            String mergeFile = AeroclubApiSupport.mergeFile(MAPPER.readTree(export), List.of(omitting));
            JsonNode preview = api.json(api.preview(mergeFile, token, "merge").andExpect(status().isOk()));
            api.importFile(mergeFile, token, preview.path("previewToken").asText(), "merge")
                    .andExpect(status().isOk());
            Airfield stored = airfields.findById(legacy.getId()).orElseThrow();
            assertEquals("Backup legacy renamed", stored.getName());
            assertEquals(LEGACY_IPV4, stored.getWebsiteUrl(), "an omitted website keeps the legacy value");

            ObjectNode clearing = omitting.deepCopy();
            clearing.putNull("websiteUrl");
            clearing.put("name", "Backup legacy cleared");
            String clearFile = AeroclubApiSupport.mergeFile(api.exportJson(token), List.of(clearing));
            JsonNode clearPreview = api.json(api.preview(clearFile, token, "merge").andExpect(status().isOk()));
            api.importFile(clearFile, token, clearPreview.path("previewToken").asText(), "merge")
                    .andExpect(status().isOk());
            assertNull(airfields.findById(legacy.getId()).orElseThrow().getWebsiteUrl(), "explicit null clears");
        } finally {
            clearWebsite(legacy);
        }
    }

    @Test
    void domainWebsitesAreAcceptedByMergeAndReplaceControls() throws Exception {
        Actors actors = actors();
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        Airfield a = airfields.saveAndFlush(owned("ctl-a-" + actors.suffix, "Control A", actors.owner,
                "https://a.example/", AirfieldVisibility.PRIVATE));
        Airfield b = airfields.saveAndFlush(owned("ctl-b-" + actors.suffix, "Control B", actors.owner, null,
                AirfieldVisibility.PRIVATE));
        try {
            String file = mutated(api.exportJson(actors.admin), a, "Control A renamed", b, "https://b.example:8443/");
            JsonNode merge = api.json(api.preview(file, actors.admin, "merge").andExpect(status().isOk()));
            api.importFile(file, actors.admin, merge.path("previewToken").asText(), "merge")
                    .andExpect(status().isOk());
            assertEquals("https://b.example:8443/", airfields.findById(b.getId()).orElseThrow().getWebsiteUrl());
            String token = actors.admin;
            String replaceFile = mutated(api.exportJson(token), a, "Control A replaced", b, "https://b3.example/");
            JsonNode replace = api.json(api.preview(replaceFile, token, "replace").andExpect(status().isOk()));
            api.importFile(replaceFile, token, replace.path("previewToken").asText(), "replace", true)
                    .andExpect(status().isOk());
            Airfield replacedB = airfields.findAll().stream()
                    .filter(field -> field.getTransferKey().equals(b.getTransferKey())).findFirst().orElseThrow();
            assertEquals("https://b3.example/", replacedB.getWebsiteUrl());
        } finally {
            clearWebsite(a);
            clearWebsite(b);
        }
    }

    // ------------------------------------------------------------------ fixtures

    private record Actors(String suffix, Pilot owner, String admin, String manager, String stranger,
            String viewer) {
    }

    private Actors actors() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Pilot owner = pilots.saveAndFlush(new Pilot("Website owner " + suffix, null, null));
        UserAccount manager = users.saveAndFlush(new UserAccount("web-manager-" + suffix,
                passwordEncoder.encode(PASSWORD), UserRole.PILOT));
        owner.getManagers().add(manager);
        pilots.saveAndFlush(owner);
        users.saveAndFlush(new UserAccount("web-stranger-" + suffix, passwordEncoder.encode(PASSWORD),
                UserRole.PILOT));
        users.saveAndFlush(new UserAccount("web-viewer-" + suffix, passwordEncoder.encode(PASSWORD),
                UserRole.VIEWER));
        return new Actors(suffix, owner, api.login("website-admin"), api.login("web-manager-" + suffix),
                api.login("web-stranger-" + suffix), api.login("web-viewer-" + suffix));
    }

    private Airfield owned(String key, String name, Pilot owner, String website, AirfieldVisibility visibility) {
        Airfield field = new Airfield(name, 41.0, 11.0, new AirfieldMetadata.Values(null,
                Set.of(AirfieldType.CONVENTIONAL), website, null));
        field.setTransferKey(key);
        field.updatePrivacy(owner, visibility);
        return field;
    }

    /** Keeps the shared database exportable for the other tests: no legacy IP website stays behind. */
    private void clearWebsite(Airfield field) {
        airfields.findById(field.getId()).ifPresent(stored -> {
            stored.update(stored.getName(), stored.getLatitude(), stored.getLongitude(),
                    new AirfieldMetadata.Values(stored.getElevationMeters(), stored.getTypes(), null,
                            stored.getMadbId()));
            airfields.saveAndFlush(stored);
        });
    }

    private ObjectNode airfieldBody(String name, String website) {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("name", name);
        body.put("latitude", 40.0);
        body.put("longitude", 8.0);
        if (website == null) {
            body.putNull("websiteUrl");
        } else {
            body.put("websiteUrl", website);
        }
        return body;
    }

    private ResultActions create(String token, Long ownerId, String name, String website) throws Exception {
        ObjectNode body = airfieldBody(name, website);
        body.put("ownerPilotId", ownerId);
        return mockMvc.perform(post("/api/airfields").header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body)));
    }

    private ObjectNode createBody(Long ownerId, ObjectNode body) {
        body.put("ownerPilotId", ownerId);
        return body;
    }

    private ResultActions postBody(String token, ObjectNode body) throws Exception {
        return mockMvc.perform(post("/api/airfields").header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body)));
    }

    private ResultActions update(String path, String token, String name, String website) throws Exception {
        return mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(airfieldBody(name,
                        website))));
    }

    private String read(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** The complete export, which holds every airfield row, website, provenance, flight and audit entry. */
    private String stateOf(String export) throws Exception {
        JsonNode root = MAPPER.readTree(export);
        assertNotNull(root.get("airfields"));
        return export;
    }

    /** A full ADMIN export file in which airfield {@code first} is renamed and {@code second} gets a website. */
    private String mutated(JsonNode export, Airfield first, String newName, Airfield second, String website)
            throws Exception {
        ObjectNode copy = (ObjectNode) export.deepCopy();
        ((ObjectNode) airfieldIn(copy, first.getTransferKey())).put("name", newName);
        ((ObjectNode) airfieldIn(copy, second.getTransferKey())).put("websiteUrl", website);
        return MAPPER.writeValueAsString(copy);
    }
}
