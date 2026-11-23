# Exclusive Browser Evidence Directories

Browser evidence should use a fresh, access-controlled directory because current writes can replace existing files.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1421`, a repeated configured guide run completed its browser scenarios but failed with `EEXIST` when an earlier T7 evidence artifact already existed. A subsequent run with a fresh evidence directory passed.

In FlightLog Dev-T10 run `Dev-T10-20261123-1450`, the Implementor and Evaluator verified that current evidence writes in `frontend/tools/browser-check.mjs` create directories recursively and can overwrite same-name files. The overwrite and write-failure regressions in `frontend/tools/browser-check.lifecycle.mjs` confirm this behavior.

## Takeaway

Use a fresh, access-controlled `FLIGHTLOG_BROWSER_EVIDENCE_DIR` for each standalone browser check or user-guide run and retain its individual outcome. `FEATURE_T7_EVIDENCE_DIR` is a deprecated fallback when the canonical setting is unset. Current evidence writes are not exclusive; same-name files can be replaced. Inspect synthetic evidence before sharing, and do not confuse an artifact-write failure after scenarios with a complete successful run.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1421`, Implementor discovery and Evaluator verification): initial.
- 2026-11-23 (FlightLog/Dev-T10, run `Dev-T10-20261123-1450`, Implementor and Evaluator): corrected current setting and write semantics while preserving the historical failure.
