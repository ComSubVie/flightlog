package com.flightlog.backend.datatransfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.user.UserRole;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BackupJsonSerializerTest {
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    void serializesACompleteJsonDocumentAtExactlySixtyFourMebibytesAndRejectsTheNextByte() throws Exception {
        BackupJsonSerializer serializer = new BackupJsonSerializer();
        int emptyUsernameLength = serializer.serialize(documentWithUsername("")).length;
        int usernameLength = Math.toIntExact(BackupJsonSerializer.MAX_BACKUP_BYTES - emptyUsernameLength);
        byte[] exact = serializer.serialize(documentWithUsername("x".repeat(usernameLength)));

        assertEquals(BackupJsonSerializer.MAX_BACKUP_BYTES, exact.length);
        try (JsonParser parser = JSON.getFactory().createParser(exact)) {
            assertEquals(JsonToken.START_OBJECT, parser.nextToken());
            JsonToken token;
            JsonToken lastToken = null;
            do {
                // Consume the entire complete JSON document without buffering its large string value.
                token = parser.nextToken();
                if (token != null) {
                    lastToken = token;
                }
            } while (token != null);
            assertEquals(JsonToken.END_OBJECT, lastToken);
        }

        ApiException oversized = assertThrows(ApiException.class,
                () -> serializer.serialize(documentWithUsername("x".repeat(usernameLength + 1))));
        assertEquals(HttpStatus.CONTENT_TOO_LARGE, oversized.getStatus());
    }

    @Test
    void assemblesAndSerializesAProvidedRetainedTargetUsingItsStableKey() throws Exception {
        AuditEntry audit = mock(AuditEntry.class);
        when(audit.getId()).thenReturn(501L);
        when(audit.getTransferKey()).thenReturn("audit-retained-target");
        when(audit.getEntityType()).thenReturn(EntityType.MODEL);
        when(audit.getEntityId()).thenReturn(902L);
        when(audit.getHistoricalTargetKey()).thenReturn("model-retained-stable-key");
        when(audit.getActorUsername()).thenReturn("synthetic-actor");
        when(audit.getAction()).thenReturn("SYNTHETIC_HISTORY");
        when(audit.getSummary()).thenReturn("Synthetic retained target reference");
        when(audit.getCreatedAt()).thenReturn(Instant.parse("2025-01-02T03:04:05Z"));
        BackupSnapshot snapshot = new BackupSnapshot(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(audit),
                List.of(new BackupRetainedTargetSnapshot(EntityType.MODEL, 902L, "model-retained-stable-key")));
        BackupDocumentAssembler assembler = new BackupDocumentAssembler(
                new BackupDirectoryRecordMapper(),
                new BackupRelatedRecordMapper(),
                new BackupActivityRecordMapper());

        BackupDocument document = assembler.assemble(snapshot);
        byte[] serialized = new BackupJsonSerializer().serialize(document);
        var json = JSON.readTree(serialized);
        var historicalTargets = json.get("historicalTargets");
        assertTrue(historicalTargets != null && historicalTargets.isArray());
        assertEquals(1, historicalTargets.size());
        var historicalTarget = historicalTargets.get(0);
        assertTrue(historicalTarget.isObject());
        assertEquals("MODEL", historicalTarget.path("type").asText());
        assertEquals("model-retained-stable-key", historicalTarget.path("key").asText());
        var removed = historicalTarget.get("removed");
        assertTrue(removed != null && removed.isBoolean());
        assertTrue(removed.booleanValue());
        assertEquals("model-retained-stable-key", json.path("auditEntries").get(0).path("targetKey").asText());
        assertThrows(IllegalArgumentException.class,
                () -> new BackupDocument.HistoricalTargetRecord(EntityType.MODEL, "key", false));
    }

    @Test
    void assemblesAndSerializesPilotImagesWithTypedReferenceAndExactBase64() throws Exception {
        Pilot pilot = mock(Pilot.class);
        when(pilot.getId()).thenReturn(701L);
        when(pilot.getTransferKey()).thenReturn("pilot-image-owner");
        PilotImage image = mock(PilotImage.class);
        when(image.getId()).thenReturn(702L);
        when(image.getTransferKey()).thenReturn("pilot-image-normalized");
        when(image.getPilot()).thenReturn(pilot);
        when(image.getContent()).thenReturn(new byte[] {1, 2, 3});
        BackupSnapshot snapshot = new BackupSnapshot(
                List.of(), List.of(pilot), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(image), List.of(), List.of(), List.of());
        BackupDocumentAssembler assembler = new BackupDocumentAssembler(
                new BackupDirectoryRecordMapper(),
                new BackupRelatedRecordMapper(),
                new BackupActivityRecordMapper());

        BackupDocument document = assembler.assemble(snapshot);
        var json = JSON.readTree(new BackupJsonSerializer().serialize(document));
        var pilotImages = json.get("pilotImages");
        assertTrue(pilotImages != null && pilotImages.isArray());
        assertEquals(1, pilotImages.size());
        var record = pilotImages.get(0);
        assertTrue(record.isObject());
        assertEquals("pilot-image-normalized", record.path("key").asText());
        assertTrue(record.path("key").isTextual());
        assertEquals("pilot-image-owner", record.path("pilotKey").asText());
        assertTrue(record.path("pilotKey").isTextual());
        assertTrue(record.path("imageBase64").isTextual());
        assertEquals(java.util.Base64.getEncoder().encodeToString(new byte[] {1, 2, 3}),
                record.path("imageBase64").asText());
    }

    @Test
    void assemblesAndSerializesSharedBatteryPilotKeysSortedWithoutLegacyPilotKey() throws Exception {
        Pilot first = mock(Pilot.class);
        when(first.getId()).thenReturn(801L);
        when(first.getTransferKey()).thenReturn("pilot-zulu");
        Pilot second = mock(Pilot.class);
        when(second.getId()).thenReturn(802L);
        when(second.getTransferKey()).thenReturn("pilot-alpha");
        Battery battery = mock(Battery.class);
        when(battery.getId()).thenReturn(803L);
        when(battery.getTransferKey()).thenReturn("battery-shared");
        when(battery.getPilots()).thenReturn(java.util.Set.of(first, second));
        when(battery.getName()).thenReturn("Shared pack");
        when(battery.getCellCount()).thenReturn(2);
        when(battery.getCapacity()).thenReturn(new java.math.BigDecimal("2200"));
        when(battery.getStatus()).thenReturn(BatteryStatus.ACTIVE);
        BackupSnapshot snapshot = new BackupSnapshot(
                List.of(), List.of(first, second), List.of(), List.of(battery), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        BackupDocumentAssembler assembler = new BackupDocumentAssembler(
                new BackupDirectoryRecordMapper(),
                new BackupRelatedRecordMapper(),
                new BackupActivityRecordMapper());
        var json = JSON.readTree(new BackupJsonSerializer().serialize(assembler.assemble(snapshot)));
        var record = json.path("batteries").get(0);
        assertTrue(record.path("pilotKeys").isArray());
        assertEquals(List.of("pilot-alpha", "pilot-zulu"),
                java.util.stream.StreamSupport.stream(record.path("pilotKeys").spliterator(), false)
                        .map(JsonNode::asText).toList());
        assertTrue(record.path("pilotKey").isMissingNode(),
                "Exports must not emit the legacy singular battery pilotKey");
    }

    @Test
    void unresolvedReferenceDoesNotInventAStableKeyFromItsNumericId() {
        BackupSnapshot snapshot = new BackupSnapshot(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());
        BackupReferenceIndex references = BackupReferenceIndex.from(snapshot);

        assertThrows(IllegalStateException.class, () -> references.keyFor(EntityType.MODEL, 902L));
    }

    private BackupDocument documentWithUsername(String username) {
        BackupDocument.UserRecord user = new BackupDocument.UserRecord();
        user.setKey("user-boundary");
        user.setUsername(username);
        user.setNameForExport("Synthetic Name");
        user.setEmailForExport(null);
        user.setPasswordHash("synthetic-hash");
        user.setRole(UserRole.VIEWER);
        return new BackupDocument(1, List.of(user),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), null);
    }
}
