# H2 Lock-Wait State Visibility

On H2, a blocked row-locking transaction needs committed-state semantics and a writer-controlled race to prove post-wait validation.

## What Happened

In FlightLog Feature-T18 run `Feature-T18-20261121-1026`, Evaluator 1 reproduced that an H2 2.4.240 `SERIALIZABLE` transaction waiting on a model-row `FOR UPDATE` could read its pre-wait snapshot after the winning writer committed and persist an overlapping flight. The affected commit paths were `FlightImportService`, `BackupImportDocumentWorkflow`, and `LegacyBackupImportService`; the accepted change uses the configured default `READ_COMMITTED` isolation for these post-lock reads. Evaluator 2 found that releasing an import and create together behind a passive third lock-holder did not prove which transaction won. Evaluator 3 verified `FlightImportApiTest.transferCommitWaitingForCrudWriteSeesCommittedFlightState`, `BackupMergeApiTest.versionedBackupCommitWaitingForCreateSeesCommittedFlightState`, and `LegacyBackupImportApiTest.legacyBackupMergeSerializesWithCreateAndReplacementValidatesAgainstRemovedRows`: each holds the public writer transaction open, observes its H2 session as the blocker of the import's model-row lock through `INFORMATION_SCHEMA.SESSIONS.BLOCKER_ID`, then commits the writer before allowing the import to proceed.

## Takeaway

When H2 mutation validation must reread state after waiting for a competing writer, verify the isolation behavior of the specific transaction path; for the Feature-T18 paths, `READ_COMMITTED` exposes the winner's committed flight to the post-lock validation. A deterministic wait regression should keep the actual public writer's write uncommitted, observe that writer blocking the consumer on the relevant lock, and commit only after the wait is established. A passive lock holder released alongside competing transactions can let the consumer win and is not evidence that it observes the competing writer's committed state. Keep this guidance bounded to the configured H2 transaction path rather than assuming it generalizes to other databases or isolation levels.

## History

- 2026-11-21 (FlightLog/Feature-T18, run `Feature-T18-20261121-1026`, Evaluator 1 discovery, Evaluator 2 finding, Evaluator 3 verification; Orchestrator closeout): initial.
