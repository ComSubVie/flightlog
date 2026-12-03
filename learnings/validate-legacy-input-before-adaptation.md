# Validate Legacy Input Before Adaptation

Validate format-specific invariants before converting legacy input into a representation that no longer preserves them.

## What Happened

In FlightLog Feature-T14 run `Feature-T14-20261118-2157`, Evaluator 2 demonstrated that legacy Replace hashed passwords and adapted six-array flights before validating original password length and new-flight relationships. The public endpoint accepted an invalid short ADMIN password and a flight whose pilot was not associated with its model; a 73-byte password was rejected later with the wrong authentication response. The Implementor moved original legacy validation ahead of adaptation on both preview and import in `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupReplacementService.java`. Evaluators 3–4 verified the correction with `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java#legacyReplaceValidatesOriginalSixArrayCredentialsAndRelationships`, which checks valid and invalid public requests plus complete state and audit preservation. Version-1 historical relationships remain on their separate validation path.

## Takeaway

Run legacy-format rules against the original parsed input before hashing, normalization, or adaptation erases information needed by those rules. Exercise both preview and confirmed commit paths and compare complete state and audit evidence after rejection. Keep the validation scoped to the legacy format; applying its new-record relationship rules to versioned historical snapshots can reject supported history.

## History

- 2026-11-19 (FlightLog/Feature-T14, run `Feature-T14-20261118-2157`, Evaluator 2 discovery, Implementor correction, Evaluator 3–4 verification): initial.
