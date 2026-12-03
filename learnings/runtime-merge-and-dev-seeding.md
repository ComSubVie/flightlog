# Runtime Merge and Dev Seeding

Runtime data-transfer merges should remain separate from the opt-in fresh-database development seed startup.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, the Implementor kept `LegacySeedParser` and `LegacyBackupImportService` on the user-triggered merge path while `DevSeedValidator.validate` retained its startup path with empty merge references; the Evaluator verified this with the fresh backend suite, including dev-profile and ordinary-bootstrap tests.

## Takeaway

Keep user-triggered merge parsing and application separate from development startup seeding. If validation is shared, make the inputs and startup behavior explicit, and test both the public merge path and existing dev-profile/default-bootstrap behavior.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Implementor discovery and Evaluator verification): initial.
