# Versioned Image Import Preserves Canonical Bytes

Calling an image normalizer does not prove that a backup importer persists the normalized bytes.

## What Happened

In FlightLog Feature-T13 run `Feature-T13-20261118-1620`, Evaluator 1 found that `BackupImportTransferValidator#validateImage` called `ModelImageProcessor.normalize` but discarded its returned bytes, while `BackupImportRelatedApplier#applyImages` persisted the original decoded input. The Implementor changed validation to require canonical input and persist those exact bytes. Evaluator 4 verified `BackupMergeApiTest#versionedImagesRequireAndPreserveExactNormalizedBytesAtThePublicBoundary`, which proves stored and re-exported bytes match the valid normalized snapshot and rejects noncanonical image bytes.

## Takeaway

For versioned snapshots that promise exact normalized image bytes, either persist the normalizer's output when the contract permits transformation or reject noncanonical input. Test the public import, persisted value, and subsequent export; exercising a normalizer only during validation is insufficient.

## History

- 2026-11-18 (FlightLog/Feature-T13, run `Feature-T13-20261118-1620`, Evaluator 1 and Implementor): initial; independently verified by Evaluator 4.
