# Runtime Merge and Dev Seeding

Runtime data-transfer merges should remain separate from the opt-in fresh-database development seed startup.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, the Implementor kept `LegacySeedParser` and `LegacyBackupImportService` on the user-triggered merge path while `DevSeedValidator.validate` retained its startup path with empty merge references; the Evaluator verified this with the fresh backend suite, including dev-profile and ordinary-bootstrap tests.

In FlightLog Dev-T16 run `Dev-T16-20261206-2129`, the owner decision allowed `dev,production` for synthetic or disposable PostgreSQL testing. The implementation keeps `dev & !production` on the H2 datasource bean, while `DevSeedRunner` remains active under `dev` and can seed the selected PostgreSQL database. The Evaluator verified the selected PostgreSQL datasource and retained disposable-PostgreSQL evidence; real or private production data remains out of scope.

## Takeaway

Keep user-triggered merge parsing and application separate from development startup seeding. If validation is shared, make the inputs and startup behavior explicit, and test both the public merge path and existing dev-profile/default-bootstrap behavior.

For overlapping Spring profiles, test the actual selected datasource and every profile-scoped startup writer. State the owner-approved policy for combined profiles before implementation. If combined profiles are allowed for synthetic testing, keep real and private production data out of the test case.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Implementor discovery and Evaluator verification): initial.
- 2026-12-06 (FlightLog/Dev-T16, run `Dev-T16-20261206-2129`, human Option B and Evaluator verification): added combined-profile datasource and seed-policy guidance.
