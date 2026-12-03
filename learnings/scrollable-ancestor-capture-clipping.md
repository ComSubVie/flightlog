# Scrollable Ancestor Capture Clipping

Controls within viewport bounds can still be clipped by a scrollable ancestor in a form capture.

## What Happened

In FlightLog Dev-T7 run `Dev-T7-20261123-0850`, Evaluator 1 found that viewport-only checks passed while modal boundaries visibly clipped required PILOT model and flight controls. Implementor 2 added scrollable-ancestor checks in `frontend/tools/browser-check.mjs`; later Evaluators verified the resulting captures and the clipped-ancestor negative regression in `frontend/tools/user-guide.node-test.mjs`.

## Takeaway

Check required controls against both viewport bounds and scrollable-ancestor clipping, including submit controls, and inspect the resulting capture rather than assuming viewport geometry proves visibility.

## History

- 2026-11-23 (FlightLog/Dev-T7, run `Dev-T7-20261123-0850`, Evaluator 1, Implementor 2, and later Evaluators): initial.
