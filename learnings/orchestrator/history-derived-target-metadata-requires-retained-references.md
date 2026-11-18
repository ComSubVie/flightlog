# History-Derived Target Metadata Requires Retained References

Removed-target metadata reconstructed from historical references must remain referenced by history that survives a merge.

## What Happened

In FlightLog Feature-T13 run `Feature-T13-20261118-1620`, Evaluator 2 found that `BackupImportTargetValidator` accepted an unreferenced removed target that `BackupReferenceIndex#historicalTargets` could not reproduce on export. `BackupImportTargetValidator#validateRetainedTargets` now accounts for incoming history and stored history not replaced by incoming stable keys. `BackupMergeApiTest#orphanHistoricalTargetDeclarationsAreRejectedWithoutChangingExportOrAudits` verifies public preview/import rejection without changing the export or local audit count; Evaluator 4 confirmed referenced historical targets remain supported.

## Takeaway

When a transfer collection is derived from references in persisted history, reject orphan metadata or persist it independently. Evaluate incoming references together with destination history that remains after replacement, and test that rejected preview/import requests preserve full state and audit counts.

## History

- 2026-11-18 (FlightLog/Feature-T13, run `Feature-T13-20261118-1620`, Evaluator 2 and Implementor): initial; independently verified by Evaluator 4.
