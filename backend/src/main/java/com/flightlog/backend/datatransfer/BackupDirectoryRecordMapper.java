package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AeroclubSource;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class BackupDirectoryRecordMapper {
    private static final Comparator<String> KEY_ORDER = Comparator.naturalOrder();

    List<BackupDocument.UserRecord> users(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.users().stream()
                .map(user -> {
                    BackupDocument.UserRecord record = new BackupDocument.UserRecord();
                    record.setKey(references.key(user));
                    record.setUsername(user.getUsername());
                    record.setNameForExport(user.getName());
                    record.setEmailForExport(user.getEmail());
                    record.setPasswordHash(user.getPasswordHash());
                    record.setRole(user.getRole());
                    return record;
                })
                .sorted(Comparator.comparing(BackupDocument.UserRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.PilotRecord> pilots(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.pilots().stream()
                .map(pilot -> pilot(pilot, references))
                .sorted(Comparator.comparing(BackupDocument.PilotRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.ModelRecord> models(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.models().stream()
                .map(model -> model(model, references))
                .sorted(Comparator.comparing(BackupDocument.ModelRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.BatteryRecord> batteries(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.batteries().stream()
                .map(battery -> new BackupDocument.BatteryRecord(
                        references.key(battery),
                        null,
                        references.sortedKeys(battery.getPilots(), EntityType.PILOT),
                        battery.getName(),
                        battery.getCellCount(),
                        battery.getCapacity(),
                        battery.getCRating(),
                        battery.getChargeCRating() == null ? null
                                : JsonNodeFactory.instance.numberNode(battery.getChargeCRating()),
                        battery.getMaxDischargeCRating() == null ? null
                                : JsonNodeFactory.instance.numberNode(battery.getMaxDischargeCRating()),
                        battery.getManufacturer() == null ? null
                                : JsonNodeFactory.instance.textNode(battery.getManufacturer()),
                        battery.getBatteryType() == null ? null
                                : JsonNodeFactory.instance.textNode(battery.getBatteryType()),
                        battery.getWeightGrams(),
                        battery.getCycles(),
                        battery.getPurchaseDate(),
                        battery.getStatus()))
                .sorted(Comparator.comparing(BackupDocument.BatteryRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.AirfieldRecord> airfields(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.airfields().stream()
                .map(airfield -> {
                    BackupDocument.AirfieldRecord item = new BackupDocument.AirfieldRecord(
                        references.key(airfield), airfield.getName(),
                        new BackupDocument.AirfieldRecord.Coordinates(airfield.getLatitude(), airfield.getLongitude()),
                        new AirfieldMetadata.Values(airfield.getElevationMeters(), airfield.getTypes(),
                                airfield.getWebsiteUrl(), airfield.getMadbId()),
                        new BackupDocument.AirfieldRecord.Privacy(
                                airfield.getOwnerPilot() == null ? null
                                        : references.keyFor(EntityType.PILOT, airfield.getOwnerPilot().getId()),
                                airfield.getVisibility()));
                    item.setSharedPilotKeysForExport(airfield.getSharedPilots().stream()
                                .map(pilot -> references.keyFor(EntityType.PILOT, pilot.getId()))
                                .sorted()
                                .toList());
                    item.setAeroclubForExport(aeroclub(airfield.getAeroclub()));
                    return item;
                })
                .sorted(Comparator.comparing(BackupDocument.AirfieldRecord::key, KEY_ORDER))
                .toList();
    }

    private BackupDocument.AeroclubRecord aeroclub(AeroclubSource source) {
        if (source == null) {
            return null;
        }
        return new BackupDocument.AeroclubRecord(source.getClubId(), source.getVereinsnummer(), source.getZvr(),
                source.getOdaLink(), source.getHomepage(), new BackupDocument.AeroclubBaseline(
                        source.getBaselineName(), source.getBaselineLatitude(), source.getBaselineLongitude(),
                        source.getBaselineWebsiteUrl()));
    }

    private BackupDocument.PilotRecord pilot(Pilot pilot, BackupReferenceIndex references) {
        return new BackupDocument.PilotRecord(
                references.key(pilot),
                pilot.getName(),
                pilot.getDescription(),
                pilot.getRegistration(),
                references.sortedKeys(pilot.getManagers(), EntityType.USER));
    }

    private BackupDocument.ModelRecord model(AircraftModel model, BackupReferenceIndex references) {
        BackupDocument.ModelRecord record = new BackupDocument.ModelRecord();
        record.setKey(references.key(model));
        record.setName(model.getName());
        record.setBuildDate(model.getBuildDate());
        record.setType(model.getType());
        record.setStatus(model.getStatus());
        record.setPilotKeys(references.sortedKeys(model.getPilots(), EntityType.PILOT));
        record.setBatteryCompatibility(model.getBatteryCompatibility());
        record.setWingspanMm(model.getWingspanMm());
        record.setLengthMm(model.getLengthMm());
        record.setWeightGrams(model.getWeightGrams());
        record.setManufacturer(model.getManufacturer());
        record.setSourceUrl(model.getSourceUrl());
        record.setNotes(model.getNotes());
        return record;
    }
}
