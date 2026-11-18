package com.flightlog.backend.datatransfer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public record LegacyMergePlan(Map<String, CollectionChanges> collections) {
    public LegacyMergePlan {
        collections = Map.copyOf(collections);
    }

    public Map<String, LegacyMergeCounts> counts() {
        Map<String, LegacyMergeCounts> result = new LinkedHashMap<>();
        collections.forEach((name, changes) ->
                result.put(name, new LegacyMergeCounts(changes.create().size(),
                        changes.update().size(), changes.noOp().size())));
        return Map.copyOf(result);
    }

    public record CollectionChanges(Set<String> create, Set<String> update, Set<String> noOp) {
        public CollectionChanges {
            create = Set.copyOf(create);
            update = Set.copyOf(update);
            noOp = Set.copyOf(noOp);
        }

        public boolean changed(String key) {
            return create.contains(key) || update.contains(key);
        }

        public boolean createKey(String key) {
            return create.contains(key);
        }
    }
}
