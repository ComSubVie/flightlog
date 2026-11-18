package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeCountsCalculator {
    private final LegacyMergeComparison comparison;

    public LegacyMergeCountsCalculator(LegacyMergeComparison comparison) {
        this.comparison = comparison;
    }

    public LegacyMergePlan plan(DevSeedData data, LegacyMergeState.Snapshot state) {
        Map<String, LegacyMergePlan.CollectionChanges> changes = new LinkedHashMap<>();
        changes.put("users", changes(data.users(), state.users(), DevSeedData.User::key,
                item -> comparison.sameUser(item, state.users().get(item.key()))));
        changes.put("pilots", changes(data.pilots(), state.pilots(), DevSeedData.Pilot::key,
                item -> comparison.samePilot(item, state)));
        changes.put("models", changes(data.models(), state.models(), DevSeedData.Model::key,
                item -> comparison.sameModel(item, state)));
        changes.put("batteries", changes(data.batteries(), state.batteries(), DevSeedData.Battery::key,
                item -> comparison.sameBattery(item, state)));
        changes.put("airfields", changes(data.airfields(), state.airfields(), DevSeedData.Airfield::key,
                item -> comparison.sameAirfield(item, state.airfields().get(item.key()))));
        changes.put("flights", changes(data.flights(), state.flights(), DevSeedData.Flight::key,
                item -> comparison.sameFlight(item, state)));
        return new LegacyMergePlan(changes);
    }

    private <T> LegacyMergePlan.CollectionChanges changes(List<T> incoming, Map<String, ?> existing,
            Function<T, String> key,
            Function<T, Boolean> unchanged) {
        Set<String> creates = new java.util.HashSet<>();
        Set<String> updates = new java.util.HashSet<>();
        Set<String> noOps = new java.util.HashSet<>();
        for (T item : incoming) {
            String stableKey = key.apply(item);
            if (!existing.containsKey(stableKey)) {
                creates.add(stableKey);
            } else if (unchanged.apply(item)) {
                noOps.add(stableKey);
            } else {
                updates.add(stableKey);
            }
        }
        return new LegacyMergePlan.CollectionChanges(creates, updates, noOps);
    }
}
