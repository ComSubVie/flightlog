package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.dev.DevSeedValidator;
import com.flightlog.backend.flight.FlightOverlapValidator;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeValidator {
    private final DevSeedValidator validator;
    private final LegacyResultingStateValidator resultingStateValidator;

    public LegacyMergeValidator(DevSeedValidator validator, LegacyResultingStateValidator resultingStateValidator) {
        this.validator = validator;
        this.resultingStateValidator = resultingStateValidator;
    }

    public void validate(DevSeedData data, LegacyMergeState.Snapshot state) {
        FlightOverlapValidator.requireNoOverlap(data.flights().stream()
                .map(flight -> new FlightOverlapValidator.FlightInterval(flight.key(),
                        flight.references().modelKey(), flight.details().takeoffAt(),
                        flight.details().durationSeconds()))
                .toList());
        try {
            validator.validateForMerge(data, state.validationReferences());
        } catch (IllegalStateException exception) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
        requireUniqueUsernames(data.users(), state.users());
        requireUniqueRegistrations(data.pilots(), state.pilots());
        resultingStateValidator.validateManagerRoles(data, state);
    }

    private void requireUniqueUsernames(List<DevSeedData.User> incoming, Map<String, UserAccount> existing) {
        Map<String, String> usernames = existing.values().stream().collect(Collectors.toMap(
                UserAccount::getUsername, UserAccount::getTransferKey));
        for (DevSeedData.User user : incoming) {
            String owner = usernames.get(user.username());
            if (owner != null && !owner.equals(user.key())) {
                throw ApiException.conflict("A username is already assigned to a different transfer identity");
            }
        }
    }

    private void requireUniqueRegistrations(List<DevSeedData.Pilot> incoming, Map<String, Pilot> existing) {
        Map<String, String> registrations = existing.values().stream()
                .filter(pilot -> pilot.getRegistration() != null)
                .collect(Collectors.toMap(Pilot::getRegistration, Pilot::getTransferKey));
        for (DevSeedData.Pilot pilot : incoming) {
            String owner = registrations.get(pilot.registration());
            if (pilot.registration() != null && owner != null && !owner.equals(pilot.key())) {
                throw ApiException.conflict("A registration is already assigned to a different transfer identity");
            }
        }
    }
}
