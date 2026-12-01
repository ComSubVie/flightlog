# Backup Decimal Merge Equality

Numerically equal `BigDecimal` values with different scales can produce false updates when backup records use Java equality.

## What Happened

In FlightLog Dev-T13, Evaluator 1 identified scale-sensitive equality for the continuous battery C-rating during version-1 Merge. The Implementor normalized equal incoming ratings against the stored value in [BackupBatteryApplier.java](../../backend/src/main/java/com/flightlog/backend/datatransfer/BackupBatteryApplier.java), and the continuation Evaluator verified the public preview and import regression in [BackupMergeApiTest.java](../../backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java). The finding concerns the `BigDecimal` record field, not the separate normalized JSON decimal-node fields.

## Takeaway

When backup no-op counts and application share record equality, compare decimal fields according to their numeric contract rather than assuming `BigDecimal.equals` ignores scale. Test a scale-only change through public preview and import, plus a genuinely changed-value control.

## History

- 2026-12-01 (FlightLog/Dev-T13, runs `Dev-T13-20261201-1518` and `Dev-T13-20261201-2117`, Evaluator 1 discovery and continuation Evaluator verification): initial.
