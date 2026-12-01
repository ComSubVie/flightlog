# Legacy Merge Nullable Destinations

Legacy inputs with required values can be valid even when their matching destination fields have since become nullable.

## What Happened

In FlightLog Dev-T13, Evaluator 1 identified that a legacy Merge comparison could call `compareTo` with a null stored battery C-rating. The Implementor guarded the destination comparison in [LegacyMergeComparison.java](../../backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java), and the continuation Evaluator verified the public preview/import regression in [LegacyBackupImportApiTest.java](../../backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java), including preservation of metadata and history and rejection of null legacy input.

## Takeaway

When destination fields become nullable, review legacy matching and comparison code independently of legacy input validation. Test a valid legacy input against a matching null destination and verify both successful Merge and preservation of destination-only data.

## History

- 2026-12-01 (FlightLog/Dev-T13, runs `Dev-T13-20261201-1518` and `Dev-T13-20261201-2117`, Evaluator 1 discovery and continuation Evaluator verification): initial.
