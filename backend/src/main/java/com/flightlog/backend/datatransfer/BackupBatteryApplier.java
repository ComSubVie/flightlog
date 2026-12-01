package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.TextNode;
import com.flightlog.backend.battery.Battery;
import java.math.BigDecimal;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class BackupBatteryApplier {
    private final LegacyMergeRepositories repositories;

    BackupBatteryApplier(LegacyMergeRepositories repositories) {
        this.repositories = repositories;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current, boolean replacing) {
        Map<String, BackupDocument.BatteryRecord> old = replacing ? Map.of()
                : current.batteries().stream().collect(Collectors.toMap(BackupDocument.BatteryRecord::key,
                        Function.identity()));
        boolean changed = false;
        for (BackupDocument.BatteryRecord incoming : document.batteries()) {
            BackupDocument.BatteryRecord item = effectiveBattery(incoming, old.get(incoming.key()));
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Battery row = state.batteries().get(item.key());
            if (row == null) {
                row = new Battery(state.pilots().get(item.pilotKey()), item.name(), item.cellCount(), item.capacity(),
                        item.cRating());
                row.setTransferKey(item.key());
            }
            row.restoreBackupFields(new Battery.BackupValues(state.pilots().get(item.pilotKey()), item.name(),
                    item.cellCount(), item.capacity(), item.cRating(), item.weightGrams(), item.cycles(),
                    item.purchaseDate(), item.status()));
            row.setMetadata(text(item.manufacturer()), text(item.batteryType()),
                    decimal(item.chargeCRating()), decimal(item.maxDischargeCRating()));
            state.batteries().put(item.key(), repositories.batteries().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    static BackupDocument.BatteryRecord effectiveBattery(BackupDocument.BatteryRecord item,
            BackupDocument.BatteryRecord previous) {
        return new BackupDocument.BatteryRecord(item.key(), item.pilotKey(), item.name(), item.cellCount(),
                item.capacity(), equivalentRating(item.cRating(), previous), chooseDecimal(item.chargeCRating(),
                        previous == null ? null : previous.chargeCRating()),
                chooseDecimal(item.maxDischargeCRating(), previous == null ? null : previous.maxDischargeCRating()),
                chooseText(item.manufacturer(), previous == null ? null : previous.manufacturer()),
                chooseText(item.batteryType(), previous == null ? null : previous.batteryType()), item.weightGrams(),
                item.cycles(), item.purchaseDate(), item.status());
    }

    private static BigDecimal equivalentRating(BigDecimal incoming, BackupDocument.BatteryRecord previous) {
        if (incoming != null && previous != null && previous.cRating() != null
                && incoming.compareTo(previous.cRating()) == 0) {
            return previous.cRating();
        }
        return incoming;
    }

    private static JsonNode chooseDecimal(JsonNode incoming, JsonNode previous) {
        JsonNode value = choose(incoming, previous);
        return value == null ? null : JsonNodeFactory.instance.numberNode(value.decimalValue());
    }

    private static JsonNode chooseText(JsonNode incoming, JsonNode previous) {
        JsonNode value = choose(incoming, previous);
        if (value == null || value.textValue().isBlank()) {
            return null;
        }
        return TextNode.valueOf(value.textValue().trim());
    }

    private static JsonNode choose(JsonNode incoming, JsonNode previous) {
        JsonNode value = incoming == null ? previous : incoming;
        return value != null && value.isNull() ? null : value;
    }

    private String text(JsonNode value) {
        if (value == null || value.isNull() || value.textValue().isBlank()) {
            return null;
        }
        return value.textValue().trim();
    }

    private BigDecimal decimal(JsonNode value) {
        return value == null || value.isNull() ? null : value.decimalValue();
    }
}
