package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AeroclubSource;

/** Converts backup Aeroclub provenance to the stored value and resolves omitted provenance on Merge. */
final class BackupAeroclubMapper {
    private BackupAeroclubMapper() {
    }

    /** Returns the incoming provenance when present, otherwise the matched record's provenance. */
    static BackupDocument.AeroclubRecord effective(BackupDocument.AirfieldRecord item,
            BackupDocument.AirfieldRecord previous) {
        if (item.aeroclubPresent()) {
            return item.aeroclub();
        }
        return previous == null ? null : previous.aeroclub();
    }

    static AeroclubSource toSource(BackupDocument.AeroclubRecord value) {
        if (value == null) {
            return null;
        }
        BackupDocument.AeroclubBaseline baseline = value.baseline();
        return new AeroclubSource(
                new AeroclubSource.Identifiers(value.clubId(), value.vereinsnummer(), value.zvr()),
                new AeroclubSource.Links(value.odaLink(), value.homepage()),
                new AeroclubSource.Baseline(baseline.name(), baseline.latitude(), baseline.longitude(),
                        baseline.websiteUrl()));
    }
}
