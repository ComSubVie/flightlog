# Transfer Identity Backfill and Seed Keys

Persisting transfer identities separately from public IDs requires both legacy-row backfill and explicit preservation of file-local seed keys.

## What Happened

In FlightLog Feature-T10, run `Feature-T10-20261117-1337`, the Implementor added generated keys to `backend/src/main/java/com/flightlog/backend/common/persistence/BaseEntity.java`, per-collection uniqueness, a startup backfill in `backend/src/main/java/com/flightlog/backend/common/persistence/TransferIdentityBackfill.java`, and explicit seed-key assignment in the three `DevSeed*Importer.java` classes. The Evaluator verified the implementation and synthetic restart and seed scenarios in `backend/src/test/java/com/flightlog/backend/TransferIdentityBackfillTest.java` and `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java`.

## Takeaway

When extending a persisted collection with transfer identities, generate keys independently of public IDs, enforce uniqueness per collection, preserve supplied seed identities, and backfill older records without changing their business state. Exercise representative pre-identity rows across restarts and verify seed key-to-record mappings and relationships using isolated synthetic data.

## History

- 2026-11-17 (FlightLog/Feature-T10, run `Feature-T10-20261117-1337`, Implementor discovery and Evaluator verification): initial.
