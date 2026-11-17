# SPA Transition Visibility Readiness

Browser visibility checks should wait for the entered page and its transition ancestors to become visible.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, an Implementor retry observed a target input at opacity 1 beneath a `.page-enter` ancestor at opacity 0. The browser runner's `visit` readiness was strengthened, and independent Evaluators verified the resulting browser journey in [browser-check.mjs](../../frontend/tools/browser-check.mjs) and the retained T6 runs.

## Takeaway

For this SPA's visibility-sensitive browser actions, bring the destination forward and wait for both the target and relevant transition ancestors to reach visible opacity. This is a bounded readiness condition for the observed page transition, not a universal rule for every page or animation system.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Implementor and verified by Evaluators): initial.
