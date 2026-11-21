# Shared Seed Guide Projections

Stable file-local keys and an allowlisted projection let isolated guide journeys reuse development examples without reusing runtime accounts.

## What Happened

In FlightLog Dev-T9 run `Dev-T9-20261121-1925`, the Implementor projected shared examples in `frontend/tools/browser-check.mjs` while retaining separately UI-created guide records. Evaluators verified stable-key lookup, reordered inputs, independent expectations, and exclusion of account fields in `frontend/tools/user-guide.node-test.mjs`.

## Takeaway

When development examples must match an isolated guide journey, project only needed non-credential fields by stable keys and retain separate runtime state. Test changed and reordered synthetic inputs, malformed required records, and credential exclusion through the actual consumer boundary.

## History

- 2026-11-21 (FlightLog/Dev-T9, run `Dev-T9-20261121-1925`, Implementor and Evaluators): initial.
