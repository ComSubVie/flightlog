# Static Documentation Credential Scans

Credential checks limited to generated browser output can miss secrets in changed static documentation.

## What Happened

In FlightLog Dev-T9 run `Dev-T9-20261121-1925`, Evaluator 3 found a bundled seed credential in the changed README despite clean generated-guide and browser-output checks. The revision removed repeated values, and Evaluator 4 checked all changed documentation against seed credentials without emitting values.

## Takeaway

When a ticket requires credential-free documentation, include its changed static sources in a scoped no-output scan as well as generated artifacts and browser privacy checks. Preserve useful local setup guidance without copying credential values into evidence.

## History

- 2026-11-21 (FlightLog/Dev-T9, run `Dev-T9-20261121-1925`, Evaluator and Implementor): initial.
