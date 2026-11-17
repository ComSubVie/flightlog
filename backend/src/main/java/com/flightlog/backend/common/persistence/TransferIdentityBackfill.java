package com.flightlog.backend.common.persistence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Backfills stable transfer keys for rows persisted before transfer identities existed.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TransferIdentityBackfill implements ApplicationRunner {
    private static final int MAX_KEY_LENGTH = 80;
    private static final List<String> TABLES = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenance_entries", "model_images", "comments", "audit_entries");

    private final JdbcTemplate jdbcTemplate;

    public TransferIdentityBackfill(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        List<BackfillRecord> updates = planBackfill();
        for (BackfillRecord record : updates) {
            int updated = jdbcTemplate.update("update " + record.table()
                            + " set transfer_key = ? where id = ? and (transfer_key is null or trim(transfer_key) = '')",
                    record.key(), record.id());
            if (updated != 1) {
                throw new IllegalStateException("Transfer identity backfill changed concurrently in "
                        + record.table() + ".");
            }
        }
    }

    private List<BackfillRecord> planBackfill() {
        List<BackfillRecord> updates = new ArrayList<>();
        for (String table : TABLES) {
            updates.addAll(planTableBackfill(table));
        }
        return updates;
    }

    private List<BackfillRecord> planTableBackfill(String table) {
        Set<String> existingKeys = new HashSet<>();
        List<StoredIdentity> identities = jdbcTemplate.query(
                "select id, transfer_key from " + table,
                (result, row) -> new StoredIdentity(result.getLong("id"), result.getString("transfer_key")));
        for (StoredIdentity identity : identities) {
            validateExistingKey(table, identity.key(), existingKeys);
        }
        return identities.stream()
                .filter(identity -> identity.key() == null || identity.key().isBlank())
                .map(identity -> new BackfillRecord(table, identity.id(), newKey(existingKeys)))
                .toList();
    }

    private void validateExistingKey(String table, String key, Set<String> existingKeys) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new IllegalStateException("Invalid transfer identity length in " + table + ".");
        }
        if (!existingKeys.add(key)) {
            throw new IllegalStateException("Duplicate transfer identity detected in " + table + ".");
        }
    }

    private String newKey(Set<String> existingKeys) {
        String key;
        do {
            key = UUID.randomUUID().toString();
        } while (!existingKeys.add(key));
        return key;
    }

    private record StoredIdentity(Long id, String key) {
    }

    private record BackfillRecord(String table, Long id, String key) {
    }
}
