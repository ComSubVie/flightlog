package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.common.web.ApiException;
import java.net.URI;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validates Aeroclub provenance and the optional transient airfield Merge precondition.
 * Malformed input is a 400. A well-formed precondition that no longer matches stored state is a 409.
 */
@Component
class BackupAeroclubValidator {
    static final String LINKED_PUBLIC_MESSAGE = "Aeroclub-linked airfields must be public";
    private static final int IDENTIFIER_MAX_LENGTH = 64;
    private static final int NAME_MAX_LENGTH = 120;
    private static final double LATITUDE_LIMIT = 90;
    private static final double LONGITUDE_LIMIT = 180;

    void validateProvenance(BackupDocument document, BackupMergeState state) {
        document.airfields().stream().filter(BackupDocument.AirfieldRecord::aeroclubPresent)
                .map(BackupDocument.AirfieldRecord::aeroclub).filter(Objects::nonNull).forEach(this::validateRecord);
        Map<String, BackupDocument.AirfieldRecord> existing = new HashMap<>();
        state.document().airfields().forEach(current -> existing.put(current.key(), current));
        Set<String> incoming = new HashSet<>();
        document.airfields().forEach(field -> incoming.add(field.key()));
        Map<String, String> holders = new HashMap<>();
        existing.values().stream().filter(current -> !incoming.contains(current.key()))
                .forEach(current -> register(holders, current.aeroclub(), current.key()));
        document.airfields().forEach(field -> register(holders, effective(field, existing.get(field.key())),
                field.key()));
        document.airfields().forEach(field -> requirePublicWhenLinked(field, existing.get(field.key())));
    }

    /** A linked airfield must end up public; the rule is checked on the effective Merge or Replace result. */
    private void requirePublicWhenLinked(BackupDocument.AirfieldRecord field, BackupDocument.AirfieldRecord previous) {
        if (effective(field, previous) == null) {
            return;
        }
        AirfieldVisibility visibility = field.visibilityPresent() ? field.visibility()
                : previous == null || previous.visibility() == null ? AirfieldVisibility.PUBLIC
                        : previous.visibility();
        require(visibility != AirfieldVisibility.PRIVATE, LINKED_PUBLIC_MESSAGE);
    }

    private BackupDocument.AeroclubRecord effective(BackupDocument.AirfieldRecord field,
            BackupDocument.AirfieldRecord previous) {
        if (field.aeroclubPresent()) {
            return field.aeroclub();
        }
        return previous == null ? null : previous.aeroclub();
    }

    private void register(Map<String, String> holders, BackupDocument.AeroclubRecord record, String key) {
        if (record != null && holders.putIfAbsent(record.clubId(), key) != null) {
            throw ApiException.badRequest("Airfield source identifiers must belong to exactly one airfield");
        }
    }

    void validatePrecondition(BackupDocument document, String mode) {
        BackupDocument.AirfieldMergePrecondition precondition = document.airfieldMergePrecondition();
        if (precondition == null) {
            return;
        }
        require(!"replace".equals(mode), "A file with an airfield merge precondition cannot be used to replace data");
        require(precondition.airfields() != null && precondition.sourceLinks() != null,
                "Airfield merge precondition is malformed");
        requireExactSelection(document, precondition.airfields());
        requireSourceLinks(document, precondition.sourceLinks());
    }

    private void requireExactSelection(BackupDocument document, List<BackupDocument.AirfieldExpectation> entries) {
        Set<String> expected = new HashSet<>();
        for (BackupDocument.AirfieldExpectation entry : entries) {
            require(entry != null && entry.key() != null && expected.add(entry.key()),
                    "Airfield merge precondition keys must be present and unique");
            validateExpectation(entry);
        }
        Set<String> selected = new HashSet<>();
        document.airfields().forEach(field -> selected.add(field.key()));
        require(expected.equals(selected),
                "Airfield merge precondition must describe exactly the selected airfields");
    }

    private void requireSourceLinks(BackupDocument document, List<BackupDocument.SourceLinkExpectation> entries) {
        Set<String> links = new HashSet<>();
        for (BackupDocument.SourceLinkExpectation link : entries) {
            require(link != null && validIdentifier(link.clubId()) && links.add(link.clubId())
                    && validHolder(link.airfieldKey()), "Airfield source link expectations must be valid and unique");
        }
        Set<String> incomingClubs = new HashSet<>();
        document.airfields().stream().filter(BackupDocument.AirfieldRecord::aeroclubPresent)
                .map(BackupDocument.AirfieldRecord::aeroclub).filter(Objects::nonNull)
                .forEach(record -> incomingClubs.add(record.clubId()));
        require(links.equals(incomingClubs),
                "Airfield merge precondition must describe every selected source identifier");
    }

    private boolean validHolder(String key) {
        return key == null || !key.isBlank();
    }

    private void validateExpectation(BackupDocument.AirfieldExpectation entry) {
        BackupDocument.AirfieldRecord state = entry.state();
        if (!entry.exists()) {
            require(state == null, "Airfield merge precondition state must be absent for a missing airfield");
            return;
        }
        require(state != null && completeRecord(entry.key(), state),
                "Airfield merge precondition state must be a complete airfield record");
        if (state.aeroclub() != null) {
            validateRecord(state.aeroclub());
        }
    }

    private boolean completeRecord(String key, BackupDocument.AirfieldRecord state) {
        return all(key.equals(state.key()), state.name() != null, state.latitude() != null,
                state.longitude() != null, state.elevationMetersPresent(), state.typesPresent(),
                state.types() != null, state.websiteUrlPresent(), state.madbIdPresent(),
                state.ownerPilotKeyPresent(), state.visibilityPresent(), state.visibility() != null,
                state.sharedPilotKeysPresent(), state.sharedPilotKeys() != null, state.aeroclubPresent());
    }

    /** Rejects any precondition that no longer matches the stored airfields and source identities. */
    void requireCurrent(BackupDocument document, BackupDocument current) {
        BackupDocument.AirfieldMergePrecondition precondition = document.airfieldMergePrecondition();
        if (precondition == null) {
            return;
        }
        Map<String, BackupDocument.AirfieldRecord> stored = new HashMap<>();
        Map<String, String> holders = new HashMap<>();
        for (BackupDocument.AirfieldRecord airfield : current.airfields()) {
            stored.put(airfield.key(), airfield);
            if (airfield.aeroclub() != null) {
                holders.put(airfield.aeroclub().clubId(), airfield.key());
            }
        }
        boolean changed = precondition.airfields().stream().anyMatch(entry -> !matches(entry, stored.get(entry.key())))
                || precondition.sourceLinks().stream()
                        .anyMatch(link -> !Objects.equals(link.airfieldKey(), holders.get(link.clubId())));
        if (changed) {
            throw ApiException.conflict(
                    "Airfield state changed after the backup was exported; generate the merge file again");
        }
    }

    private boolean matches(BackupDocument.AirfieldExpectation entry, BackupDocument.AirfieldRecord actual) {
        return entry.exists() ? entry.state().equals(actual) : actual == null;
    }

    private void validateRecord(BackupDocument.AeroclubRecord record) {
        require(validIdentifier(record.clubId()), "Airfield source club identifier is invalid");
        require(validOptionalIdentifier(record.vereinsnummer()), "Airfield source association number is invalid");
        require(validOptionalIdentifier(record.zvr()), "Airfield source ZVR is invalid");
        requireCanonicalUrl(record.odaLink());
        requireCanonicalUrl(record.homepage());
        BackupDocument.AeroclubBaseline baseline = record.baseline();
        require(baseline != null && validBaseline(baseline), "Airfield source baseline is invalid");
        requireCanonicalUrl(baseline.websiteUrl());
        require(baseline.websiteUrl() == null || Arrays.asList(record.odaLink(), record.homepage()).contains(baseline.websiteUrl()),
                "Airfield source baseline website must be a candidate link or empty");
    }

    private boolean validBaseline(BackupDocument.AeroclubBaseline baseline) {
        return all(baseline.name() != null, validName(baseline.name()),
                validCoordinate(baseline.latitude(), LATITUDE_LIMIT),
                validCoordinate(baseline.longitude(), LONGITUDE_LIMIT));
    }

    private boolean validName(String name) {
        return name != null && !name.isBlank() && name.length() <= NAME_MAX_LENGTH;
    }

    private boolean validCoordinate(Double value, double limit) {
        return value != null && Double.isFinite(value) && Math.abs(value) <= limit;
    }

    private boolean validOptionalIdentifier(String value) {
        return value == null || validIdentifier(value);
    }

    private boolean validIdentifier(String value) {
        return value != null && !value.isEmpty() && value.length() <= IDENTIFIER_MAX_LENGTH
                && value.equals(value.strip()) && value.chars().noneMatch(Character::isISOControl);
    }

    private void requireCanonicalUrl(String value) {
        if (value != null) {
            require(value.equals(AirfieldMetadata.normalizeWebsiteUrl(value)),
                    "Airfield source link must be a canonical absolute HTTP(S) URL");
            require(hasDomainName(value), "Airfield source link must use a domain name, not an IP address");
        }
    }

    private boolean all(boolean... checks) {
        for (boolean check : checks) {
            if (!check) {
                return false;
            }
        }
        return true;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }

    /** Source links use domain names. Bracketed IPv6 literals and hosts whose last label is not alphabetic
     *  (dotted IPv4 and bare numbers) are not domain names. Local airfield websites are not affected. */
    private boolean hasDomainName(String url) {
        String host = URI.create(url).getHost();
        if (host == null || host.startsWith("[")) {
            return false;
        }
        String trimmed = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        String lastLabel = trimmed.substring(trimmed.lastIndexOf('.') + 1);
        return !lastLabel.isEmpty() && Character.isLetter(lastLabel.charAt(0));
    }
}
