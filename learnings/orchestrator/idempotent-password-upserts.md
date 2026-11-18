# Idempotent Password Upserts

Password upserts can avoid false changes by comparing submitted plaintext with the stored hash before encoding again.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, `LegacyMergeComparison.sameUser` and `LegacyPeopleApplier.applyUsers` used `PasswordEncoder.matches` to retain the current hash when an imported password was unchanged; `LegacyBackupImportApiTest.legacyMergeUpsert` verified hash stability and no repeat audit writes, and the Evaluator independently accepted the behavior.

## Takeaway

When an import accepts plaintext for an existing account, compare it with the stored encoded value before generating a new hash. Reuse the existing hash for an unchanged password so a repeated import remains a true no-op; never expose or log the plaintext.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Implementor discovery and Evaluator verification): initial.
