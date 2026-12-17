package com.flightlog.backend.flight;

import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Fingerprints current references, permissions, and flight edges for preview binding. */
@Component
final class FlightImportStateHasher {
    private final FlightImportSource source;
    private final CommentRepository comments;
    private final AuditEntryRepository audits;

    FlightImportStateHasher(FlightImportSource source, CommentRepository comments, AuditEntryRepository audits) {
        this.source = source;
        this.comments = comments;
        this.audits = audits;
    }

    String digest() {
        List<String> state = new ArrayList<>();
        FlightImportSource.ReferenceIndex references = source.referenceIndex();
        appendPilots(state, references);
        appendModels(state, references);
        appendBatteries(state, references);
        appendAirfields(state, references);
        appendFlights(state, references);
        appendHistory(state);
        return hash(state);
    }

    private void appendHistory(List<String> state) {
        comments.findAll().stream().sorted(Comparator.comparing(Comment::getTransferKey)).forEach(comment ->
                state.add("C:" + comment.getTransferKey() + ":" + comment.getVersion() + ":"
                        + comment.getEntityType() + ":" + comment.getEntityId() + ":"
                        + comment.getHistoricalTargetKey() + ":" + comment.getAuthorUsername() + ":"
                        + comment.getCreatedAt() + ":" + encodedEvent(comment.getText())));
        audits.findAll().stream().sorted(Comparator.comparing(AuditEntry::getTransferKey)).forEach(audit ->
                state.add("D:" + audit.getTransferKey() + ":" + audit.getVersion() + ":"
                        + audit.getEntityType() + ":" + audit.getEntityId() + ":"
                        + audit.getHistoricalTargetKey() + ":" + audit.getActorUsername() + ":"
                        + audit.getAction() + ":" + audit.getCreatedAt() + ":" + encodedEvent(audit.getSummary())));
    }

    private void appendPilots(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.pilots().values().stream()
                .sorted(Comparator.comparing(Pilot::getTransferKey)).forEach(pilot ->
                        state.add("P:" + pilot.getTransferKey() + ":" + pilot.getVersion() + ":" + pilot.getName() + ":"
                                + pilot.getManagers().stream().map(UserAccount::getId).sorted().toList()));
    }

    private void appendModels(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.models().values().stream()
                .sorted(Comparator.comparing(AircraftModel::getTransferKey)).forEach(model ->
                        state.add("M:" + model.getTransferKey() + ":" + model.getVersion() + ":" + model.getName() + ":"
                                + model.getPilots().stream().map(Pilot::getTransferKey).sorted().toList()));
    }

    private void appendBatteries(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.batteries().values().stream()
                .sorted(Comparator.comparing(Battery::getTransferKey)).forEach(battery ->
                        state.add("B:" + battery.getTransferKey() + ":" + battery.getVersion() + ":"
                                + battery.getPilots().stream().map(Pilot::getTransferKey).sorted().toList()
                                + ":" + battery.getStatus()));
    }

    private void appendAirfields(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.airfields().values().stream()
                .sorted(Comparator.comparing(
                        com.flightlog.backend.airfield.Airfield::getTransferKey)).forEach(airfield ->
                        state.add("A:" + airfield.getTransferKey() + ":" + airfield.getVersion() + ":"
                                + airfield.getName()
                                + ":" + (airfield.getOwnerPilot() == null
                                        ? "null" : airfield.getOwnerPilot().getTransferKey()) + ":"
                                + airfield.getVisibility() + ":"
                                + airfield.getSharedPilots().stream().map(Pilot::getTransferKey).sorted().toList()));
    }

    private void appendFlights(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.flights().values().stream().sorted(Comparator.comparing(Flight::getTransferKey)).forEach(flight ->
                state.add("F:" + flight.getTransferKey() + ":" + flight.getVersion() + ":" + flight.getPilot().getTransferKey() + ":"
                        + flight.getAirfield().getTransferKey() + ":" + flight.getModel().getTransferKey() + ":"
                        + flight.getTakeoffAt() + ":" + flight.getDurationSeconds() + ":" + encodedEvent(flight.getEvent())
                        + ":" + flight.getTakeoffLandingCount() + ":" + flight.getBatteryConnectionMode() + ":"
                        + flight.getBatteries().stream().map(Battery::getTransferKey).sorted().toList()));
    }

    private String encodedEvent(String event) {
        return event == null ? "null" : "text:" + java.util.Base64.getEncoder()
                .encodeToString(event.getBytes(StandardCharsets.UTF_8));
    }

    private String hash(List<String> values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
