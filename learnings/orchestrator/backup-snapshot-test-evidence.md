# Backup Snapshot Test Evidence

Backup regressions must establish complete successful snapshots and complete serialized boundary behavior, not only absence of late data or a limiter's internals.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1702`, independent evaluation identified that a concurrent snapshot test checking only absent late writes could accept an empty success, and a stream-only limit test did not establish the full JSON boundary. `BackupSnapshotConcurrencyTest` was strengthened to assert the pre-write baseline and associations; Evaluator 4 observed its successful `200` branch. `BackupJsonSerializerTest` also exercises an actual complete document at the exact limit and the next byte. The ticket remained unaccepted for a separate negotiation defect.

## Takeaway

For a successful concurrent snapshot, assert all expected pre-write records and relationships in addition to excluding post-read writes; separately verify explicit failure without a partial payload. For a byte limit on serialized output, exercise the complete valid output at the boundary, the next byte, and the public error response.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1702`, Evaluators 1, 3 and 4): initial.
