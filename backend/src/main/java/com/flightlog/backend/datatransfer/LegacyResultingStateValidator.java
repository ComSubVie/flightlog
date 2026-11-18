package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyResultingStateValidator {
    public void validateManagerRoles(DevSeedData data, LegacyMergeState.Snapshot state) {
        Map<String, UserRole> roles = state.users().values().stream()
                .collect(Collectors.toMap(UserAccount::getTransferKey, UserAccount::getRole));
        data.users().forEach(user -> roles.put(user.key(), user.role()));
        Map<String, DevSeedData.Pilot> incomingPilots = data.pilots().stream()
                .collect(Collectors.toMap(DevSeedData.Pilot::key, pilot -> pilot));
        for (Pilot storedPilot : state.pilots().values()) {
            DevSeedData.Pilot incomingPilot = incomingPilots.get(storedPilot.getTransferKey());
            var managerKeys = incomingPilot == null
                    ? storedPilot.getManagers().stream().map(UserAccount::getTransferKey).toList()
                    : incomingPilot.managerKeys();
            managerKeys.forEach(key -> requirePilotRole(roles.get(key)));
        }
    }

    private void requirePilotRole(UserRole role) {
        if (role != UserRole.PILOT) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
    }
}
