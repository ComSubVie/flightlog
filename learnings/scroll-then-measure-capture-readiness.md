# Scroll Then Measure Capture Readiness

Capture-ready geometry must be measured after the target is brought into the rendered viewport.

## What Happened

In FlightLog Dev-T25 run `Dev-T25-20261208-1454`, the Implementor and Evaluator found that a below-the-fold capture target could fail a visibility probe only because the current scroll position kept it outside the viewport. The readiness check first used `element.scrollIntoView(...)` and a double `requestAnimationFrame` wait, then measured rendered bounds and text. This matched `captureDocumentRegions`'s existing per-tile scroll-then-measure order. The later Evaluator found no existing topic that covered this exact failure mode.

## Takeaway

Before a capture readiness check measures a target that can be below the fold, scroll the target into view and wait for the browser to render its new position. Then check visibility, clipping, text, and enabled state. Do not treat an out-of-viewport result as evidence of a real content or layout defect before the scroll occurs.

## History

- 2026-12-08 (FlightLog/Dev-T25, run `Dev-T25-20261208-1454`, Implementor and Evaluator 1): initial.
