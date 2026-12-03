# Backup Relationship Omission Semantics

Backup omission rules for relationship sets must be specified independently from scalar metadata defaults.

## What Happened

In FlightLog Feature-T22, Evaluator 1 verified the versioned and six-array legacy airfield-share backup behavior in run `Feature-T22-20261124-2106`. `BackupMergeApiTest#legacySixArrayMergePreservesMatchedAirfieldMetadataAndDefaultsNewRows`, `#legacyMergePreviewBindsEachAirfieldMetadataFieldWithoutVersionChanges`, and `#airfieldPrivacyBackupsRoundTripPrivateOwnershipAndLegacyOmissionDefaults` prove that an omitted share set preserves a matched record during Merge, defaults empty for a new Merge record, and clears on Replace. This relationship rule is distinct from the separate legacy privacy-metadata defaults.

## Takeaway

Document omission semantics per field category instead of inferring relationship behavior from scalar metadata. Test matched and new records on Merge, omitted relationships on Replace, explicit complete sets, and preservation of historical references through the public backup flow.

## History

- 2026-11-30 (FlightLog/Feature-T22, run `Feature-T22-20261124-2106`, Evaluator 1 verification): initial.
