# Fresh Check Does Not Refresh Retained Ticket Screenshots

A fresh tool-managed `run-ticket.mjs check` recreates browser screenshots only when `FLIGHTLOG_BROWSER_EVIDENCE_DIR` is inherited.

## What Happened

In FlightLog Bug-T19 run `Bug-T19-20261219-163001`, the Evaluator reran the complete check as check attempt 5 without `FLIGHTLOG_BROWSER_EVIDENCE_DIR`. `captureTicketEvidence` in `frontend/tools/browser-check.mjs` returns `null` when `evidenceDir` is unset (`frontend/tools/browser-check.mjs:10639`), and the `run` helper in `harness/scripts/run-ticket.mjs` spawns profile commands with the inherited environment. The six retained screenshots kept their timestamps from check attempt 4 while check attempt 5 ran the browser scenarios. The fresh check passed, but it did not regenerate the handoff-cited files. Evaluator pass 1 discovery in `harness/runs/Bug-T19-20261219-163001/evaluation-1.md`.

## Takeaway

Inspect the retained evidence files named by the handoff and their timestamps even after a fresh check passes, and do not assume the fresh check regenerated them. Set `FLIGHTLOG_BROWSER_EVIDENCE_DIR` deliberately when a run must write new screenshots into the evidence directory.

## History

- 2026-12-19 (FlightLog/Bug-T19, run `Bug-T19-20261219-163001`, Evaluator pass 1): initial.
