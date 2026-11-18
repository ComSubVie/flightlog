# Exclusive Browser Evidence Directories

The configured browser runner creates evidence exclusively, so reusing its evidence directory can fail after scenarios succeed.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1421`, a repeated configured guide run completed its browser scenarios but failed with `EEXIST` when an earlier T7 evidence artifact already existed. A subsequent run with a fresh evidence directory passed. The runner's evidence writes in `frontend/tools/browser-check.mjs` use exclusive creation.

## Takeaway

Use a fresh `FEATURE_T7_EVIDENCE_DIR` for each configured browser run and retain its individual outcome. Do not confuse an artifact-write failure after scenarios with a complete successful run.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1421`, Implementor discovery and Evaluator verification): initial.
