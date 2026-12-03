# History-Derived Target Metadata Requires Retained References

Removed-target metadata reconstructed from historical references must remain referenced by history that survives a merge.

## What Happened

In FlightLog Feature-T13 run `Feature-T13-20261118-1620`, Evaluator 2 found that `BackupImportTargetValidator` accepted an unreferenced removed target that `BackupReferenceIndex#historicalTargets` could not reproduce on export. `BackupImportTargetValidator#validateRetainedTargets` now accounts for incoming history and stored history not replaced by incoming stable keys. `BackupMergeApiTest#orphanHistoricalTargetDeclarationsAreRejectedWithoutChangingExportOrAudits` verifies public preview/import rejection without changing the export or local audit count; Evaluator 4 confirmed referenced historical targets remain supported.

In FlightLog Feature-T17 run `Feature-T17-20261119-2139`, Evaluator 1 found that numeric-ID-only live comment/audit queries could expose or re-key history after a flight ID was reused. Implementor revision 1 made live reads target-aware, made removal assign historical keys only to unkeyed rows, and grouped retained backup targets by typed stable identity. Evaluator 3 verified a public regression covering ID reuse, a second removal, preserved tombstones, and complete JSON export/merge equality.

## Takeaway

When a transfer collection is derived from references in persisted history, reject orphan metadata or persist it independently. Evaluate incoming references together with destination history that remains after replacement, and test that rejected preview/import requests preserve full state and audit counts.

For flight history with reusable numeric IDs, ensure live readers select only unkeyed legacy rows or rows belonging to the current stable target, and never overwrite an existing retained key during later removal. Group multiple retained targets by typed stable identity rather than the recycled numeric ID, while rejecting contradictory source IDs for one stable key. Verify the behavior through public history reads, a later removal, and a complete backup export/merge round trip.

## History

- 2026-11-18 (FlightLog/Feature-T13, run `Feature-T13-20261118-1620`, Evaluator 2 and Implementor): initial; independently verified by Evaluator 4.
- 2026-11-19 (FlightLog/Feature-T17, run `Feature-T17-20261119-2139`, Evaluator 1 finding, Implementor revision 1, Evaluator 3 verification): added live-consumer stable-target identity and numeric-ID-reuse guidance.
