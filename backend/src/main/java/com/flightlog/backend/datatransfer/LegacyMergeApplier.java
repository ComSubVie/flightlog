package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeApplier {
    private final LegacyPeopleApplier peopleApplier;
    private final LegacyResourceApplier resourceApplier;
    private final LegacyFlightApplier flightApplier;

    public LegacyMergeApplier(LegacyPeopleApplier peopleApplier, LegacyResourceApplier resourceApplier,
            LegacyFlightApplier flightApplier) {
        this.peopleApplier = peopleApplier;
        this.resourceApplier = resourceApplier;
        this.flightApplier = flightApplier;
    }

    public boolean apply(DevSeedData data, LegacyMergeRows rows, LegacyMergePlan plan) {
        boolean currentUserChanged = peopleApplier.apply(data, rows, plan);
        resourceApplier.apply(data, rows, plan);
        flightApplier.apply(data, rows, plan);
        return currentUserChanged;
    }
}
