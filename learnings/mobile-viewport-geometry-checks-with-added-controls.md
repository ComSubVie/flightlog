# Mobile Viewport Geometry Checks After Adding an In-Flow Control

Adding an in-flow control to a mobile register or statistics toolbar can break existing single-viewport browser geometry checks that require distant regions to fit in one 390x844 frame.

## What Happened

In FlightLog Feature-T59 run `Feature-T59-20261231-1459`, the new saved-view control made the existing `ADMIN: battery-health-admin` and `ADMIN: statistics-admin` mobile evidence checks fail: the battery search form plus the health cell, and the wrapped statistics filters plus the timeline chart, no longer fit in one 390x844 viewport at the same time. The failure is retained in `harness/runs/Feature-T59-20261231-1459/check-1/04-profile-3.log` (exit 1). The Implementor split those geometry checks to verify each region at its own scroll position while keeping the no-overflow assertions and the `statistics-page-mobile` capture; the fixed browser run passed in `harness/runs/Feature-T59-20261231-1459/check-2/04-profile-3.log` and `check-5/03-profile-3.log` (both exit 0). The changed checks are in [browser-check.mjs](../frontend/tools/browser-check.mjs:13400) and [browser-check.mjs](../frontend/tools/browser-check.mjs:20155). Evaluator pass 1 reviewed and accepted the adaptation as a ticket-driven consequence of the required control (`harness/runs/Feature-T59-20261231-1459/evaluation-1.md`).

## Takeaway

Before adding an in-flow control to a mobile toolbar or filter area, check existing browser scenarios that assert several distant regions fit in one viewport. When the added control makes that impossible, verify each region at its own scroll position instead of dropping the check, keep the page-level no-overflow assertion, and keep the retained evidence capture. Do not weaken the geometry assertions beyond what the required control changes.

## History

- 2026-12-31 (FlightLog/Feature-T59, run `Feature-T59-20261231-1459`, Implementor candidate verified by Evaluator pass 1 and pass 2, Orchestrator persistence): initial.
