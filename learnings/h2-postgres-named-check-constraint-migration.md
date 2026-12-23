# Named Check Constraint Migration for H2 and PostgreSQL

Replace an unnamed inline column check with an explicit named table check by dropping each database default name with `IF EXISTS`.

## What Happened

In FlightLog Feature-T41 run `Feature-T41-20261223-1408`, the Implementor changed the `models.status` check to accept `RETIRED` in [V9__allow_retired_model_status.sql](../backend/src/main/resources/db/migration/V9__allow_retired_model_status.sql). [V1__create_flightlog_schema.sql](../backend/src/main/resources/db/migration/V1__create_flightlog_schema.sql) declares the original check inline on the column without a name. PostgreSQL names that inline check `models_status_check`, while H2 2.5.252 generates the name `CONSTRAINT_87DE` for the full V1 `models` table. V9 drops both names with `if exists` and adds one named table-level constraint `ck_models_status`. The Implementor pass 1 candidate was verified by Evaluator pass 1 against [DatabaseMigrationTest.java](../backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java) and an independent H2 probe. Evaluator pass 1 found that the H2 generated name depends on the complete table definition and the H2 version: a shortened two-column `models` table gives a different name and can falsely suggest that the drop failed. PostgreSQL execution stays source review only because the repository has no PostgreSQL test harness.

## Takeaway

For a portable check-constraint replacement, inspect the original migration to learn whether the constraint is inline or table-level, drop every database default name with `IF EXISTS`, and add one explicit name with a table-level `CHECK`. Test the new migration against the real previous migration file and H2 runtime version instead of a shortened probe table, and treat any leftover original constraint as a migration failure. Recheck the generated H2 name if H2 or the table definition changes, and keep PostgreSQL evidence clearly labeled as source review when no PostgreSQL harness exists.

## History

- 2026-12-23 (FlightLog/Feature-T41, run `Feature-T41-20261223-1408`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
