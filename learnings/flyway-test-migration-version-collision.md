# Flyway Test Migrations Share the Main Version Sequence

A new main migration version must avoid versions already used by test-only migrations on the test classpath.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, the test classpath contains [V3__add_flight_review_marker.sql](../backend/src/test/resources/db/test-migration/V3__add_flight_review_marker.sql) while the main migrations ended at V2. Naming the new account migration `V3` made Flyway fail with more than one migration for version 3 during startup and tests. The migration was renamed to [V4__add_user_name_email.sql](../backend/src/main/resources/db/migration/V4__add_user_name_email.sql), and [DatabaseMigrationTest.java](../backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java) checks the pre-migration backfill and email-shaped-username preservation. Evaluators 1 and 2 verified the migration behavior.

## Takeaway

Before adding a main Flyway migration, inspect both `src/main/resources/db/migration` and test-only migration locations such as `src/test/resources/db/test-migration`, and choose a version above every existing main and test version. Run the migration tests after adding or renaming a migration. Also update the baseline `DatabaseMigrationTest` assertions for the new latest version and executed migration counts, and declare that test path in a tool-managed ticket execution profile; otherwise the profile check rejects the required update.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 1 discovery, Evaluators 1 and 2 verification): initial.
- 2026-12-17 (FlightLog/Feature-T31, runs `Feature-T31-20261217-201543` and `Feature-T31-20261217-2100`, Implementor pass 1 candidate in the stopped run, Orchestrator verification, ticket amendment 5f47303b93926e7cebde3a35e1f15c47fbd01ea9): added the baseline migration test update and profile path requirement.
